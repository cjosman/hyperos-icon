package com.hypericon.studio.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hypericon.studio.cache.IconDiskCache
import com.hypericon.studio.data.AppRepository
import com.hypericon.studio.data.RootWallpaperProvider
import com.hypericon.studio.data.StylePreferences
import com.hypericon.studio.engine.IconEngine
import com.hypericon.studio.model.BackupRecord
import com.hypericon.studio.model.IconMode
import com.hypericon.studio.model.IconStyleConfig
import com.hypericon.studio.model.InstalledApp
import com.hypericon.studio.model.PaletteColor
import com.hypericon.studio.model.ThemeInspectionReport
import com.hypericon.studio.packager.ThemePackager
import com.hypericon.studio.packager.ThemeSchemaDetector
import com.hypericon.studio.root.BackupManager
import com.hypericon.studio.root.InjectionStep
import com.hypericon.studio.root.RootLauncherPidProvider
import com.hypericon.studio.root.RootShellManager
import com.hypericon.studio.root.RootStatus
import com.hypericon.studio.root.RootThemeInjector
import com.hypericon.studio.root.RootThemeInspector
import com.hypericon.studio.root.SafeModeWatchdog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class ThemeActionState(
    val title: String,
    val message: String,
    val current: Int = 0,
    val total: Int = 0,
    val currentAppLabel: String = "",
    val isFinished: Boolean = false,
    val isSuccess: Boolean = false
)

data class MainUiState(
    val rootStatus: RootStatus = RootStatus.CHECKING,
    val apps: List<InstalledApp> = emptyList(),
    val searchQuery: String = "",
    val styleConfig: IconStyleConfig = IconStyleConfig(),
    val renderedIcons: Map<String, Bitmap> = emptyMap(),
    val renderDurationMs: Long = 0L,
    val isLoadingApps: Boolean = false,
    val isRenderingIcons: Boolean = false,
    val wallpaperBitmap: Bitmap? = null,
    val paletteColors: List<PaletteColor> = RootWallpaperProvider.DEFAULT_IOS_PALETTE,
    val wallpaperSource: String = "Varsayılan iOS Paleti",
    val inspectionReport: ThemeInspectionReport? = null,
    val isInspecting: Boolean = false,
    val backupRecord: BackupRecord? = null,
    val diskCacheSizeBytes: Long = 0L,
    val incrementalPatchEnabled: Boolean = true,
    val isDiagnosticsOpen: Boolean = false,
    val themeAction: ThemeActionState? = null
) {
    val filteredApps: List<InstalledApp>
        get() = if (searchQuery.isBlank()) {
            apps
        } else {
            val q = searchQuery.trim()
            apps.filter {
                it.label.contains(q, ignoreCase = true) ||
                    it.packageName.contains(q, ignoreCase = true)
            }
        }
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val rootShellManager = RootShellManager()
    private val themeInspector = RootThemeInspector(application, rootShellManager)
    private val backupManager = BackupManager(application, rootShellManager)
    private val appRepository = AppRepository(application)
    private val wallpaperProvider = RootWallpaperProvider(application, rootShellManager)
    private val stylePreferences = StylePreferences(application)
    private val diskCache = IconDiskCache(application)
    private val iconEngine = IconEngine(iconSizePx = 192)
    private val schemaDetector = ThemeSchemaDetector(application, rootShellManager)
    private val themePackager = ThemePackager(application, iconEngine, schemaDetector, diskCache)
    private val safeModeWatchdog = SafeModeWatchdog(
        pidProvider = RootLauncherPidProvider(rootShellManager),
        stylePreferences = stylePreferences
    )
    private val themeInjector = RootThemeInjector(
        rootShell = rootShellManager,
        backupManager = backupManager,
        safeModeWatchdog = safeModeWatchdog
    )

    private val rawIconCache = HashMap<String, Drawable?>()

    private val _uiState = MutableStateFlow(
        MainUiState(
            styleConfig = stylePreferences.load(),
            diskCacheSizeBytes = diskCache.cacheSizeBytes(),
            incrementalPatchEnabled = stylePreferences.isIncrementalPatchEnabled()
        )
    )
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private var debounceRenderJob: Job? = null
    private var renderJob: Job? = null
    private var actionJob: Job? = null
    private var hasInitializedData = false

    init {
        checkRootAndInitialize()
    }

    fun retryRootCheck() {
        hasInitializedData = false
        checkRootAndInitialize()
    }

    private fun checkRootAndInitialize() {
        viewModelScope.launch {
            _uiState.update { it.copy(rootStatus = RootStatus.CHECKING) }
            val granted = rootShellManager.isRootGranted()
            _uiState.update {
                it.copy(rootStatus = if (granted) RootStatus.GRANTED else RootStatus.DENIED)
            }
            if (granted && !hasInitializedData) {
                hasInitializedData = true
                loadInitialData()
            }
        }
    }

    private fun loadInitialData() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingApps = true) }
            val apps = appRepository.loadLauncherApps()
            _uiState.update { it.copy(apps = apps, isLoadingApps = false) }
            triggerRender(immediate = true)
        }

        viewModelScope.launch {
            val wallpaperData = wallpaperProvider.loadWallpaperData()
            _uiState.update { state ->
                state.copy(
                    wallpaperBitmap = wallpaperData.previewBitmap,
                    paletteColors = wallpaperData.paletteColors,
                    wallpaperSource = wallpaperData.sourceDescription
                )
            }
        }

        viewModelScope.launch {
            val backup = backupManager.ensureInitialBackup()
            _uiState.update { it.copy(backupRecord = backup) }
        }

        rescanDiagnostics()
    }

    fun rescanDiagnostics() {
        viewModelScope.launch {
            _uiState.update { it.copy(isInspecting = true) }
            val report = themeInspector.inspect()
            val backup = backupManager.ensureInitialBackup()
            val cacheBytes = withContext(Dispatchers.IO) { diskCache.cacheSizeBytes() }
            _uiState.update {
                it.copy(
                    inspectionReport = report,
                    backupRecord = backup,
                    diskCacheSizeBytes = cacheBytes,
                    isInspecting = false
                )
            }
        }
    }

    fun setDiagnosticsOpen(open: Boolean) {
        if (open) {
            viewModelScope.launch(Dispatchers.IO) {
                val bytes = diskCache.cacheSizeBytes()
                _uiState.update {
                    it.copy(
                        isDiagnosticsOpen = true,
                        diskCacheSizeBytes = bytes,
                        incrementalPatchEnabled = stylePreferences.isIncrementalPatchEnabled()
                    )
                }
            }
        } else {
            _uiState.update { it.copy(isDiagnosticsOpen = false) }
        }
    }

    fun clearDiskCache() {
        viewModelScope.launch(Dispatchers.IO) {
            diskCache.clearAll()
            _uiState.update { it.copy(diskCacheSizeBytes = diskCache.cacheSizeBytes()) }
        }
    }

    fun setIncrementalPatchEnabled(enabled: Boolean) {
        stylePreferences.setIncrementalPatchEnabled(enabled)
        _uiState.update { it.copy(incrementalPatchEnabled = enabled) }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun updateSystemDarkMode(isDark: Boolean) {
        val current = _uiState.value.styleConfig
        if (current.isSystemDark == isDark) return
        _uiState.update { it.copy(styleConfig = current.copy(isSystemDark = isDark)) }
        if (current.mode == IconMode.AUTO && _uiState.value.apps.isNotEmpty()) {
            triggerRender(immediate = true)
        }
    }

    fun selectMode(mode: IconMode) {
        val current = _uiState.value.styleConfig
        if (current.mode == mode) return
        _uiState.update { it.copy(styleConfig = current.copy(mode = mode)) }
        triggerRender(immediate = true)
    }

    fun updateTintHue(hue: Float) {
        val clamped = hue.coerceIn(0f, 360f)
        _uiState.update {
            it.copy(styleConfig = it.styleConfig.copy(tintHue = clamped))
        }
        triggerRender(immediate = false)
    }

    fun updateTintIntensity(intensity: Float) {
        val clamped = intensity.coerceIn(0.15f, 1.0f)
        _uiState.update {
            it.copy(styleConfig = it.styleConfig.copy(tintIntensity = clamped))
        }
        triggerRender(immediate = false)
    }

    fun applyCurrentTheme() {
        if (actionJob?.isActive == true) return
        val apps = _uiState.value.apps
        val config = _uiState.value.styleConfig
        if (apps.isEmpty()) return

        actionJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    themeAction = ThemeActionState(
                        title = "Tema Uygulanıyor",
                        message = "Hazırlanıyor...",
                        current = 0,
                        total = apps.size
                    )
                )
            }

            var stagedFile: File? = null
            val packageResult = runCatching {
                themePackager.packageTheme(
                    apps = apps,
                    styleConfig = config,
                    iconLoader = { app ->
                        synchronized(rawIconCache) {
                            rawIconCache.getOrPut(app.componentKey) {
                                appRepository.loadAppIcon(app)
                            }
                        }
                    },
                    preserveStockMeta = true
                ).collect { progress ->
                    if (progress.stagedArchive != null) {
                        stagedFile = progress.stagedArchive
                    }
                    _uiState.update { state ->
                        state.copy(
                            themeAction = ThemeActionState(
                                title = "Tema Uygulanıyor",
                                message = progress.stageMessage,
                                current = progress.current,
                                total = progress.total,
                                currentAppLabel = progress.currentAppLabel
                            )
                        )
                    }
                }
            }

            if (packageResult.isFailure || stagedFile == null) {
                val errMsg = packageResult.exceptionOrNull()?.message ?: "Arşiv oluşturulamadı."
                _uiState.update { state ->
                    state.copy(
                        themeAction = ThemeActionState(
                            title = "Paketleme Hatası",
                            message = errMsg,
                            isFinished = true,
                            isSuccess = false
                        )
                    )
                }
                return@launch
            }

            stylePreferences.save(config)
            themeInjector.applyTheme(
                stagedArchive = stagedFile!!,
                watchdogScope = viewModelScope
            ).collect { step ->
                when (step) {
                    is InjectionStep.Progress -> {
                        _uiState.update { state ->
                            state.copy(
                                themeAction = ThemeActionState(
                                    title = "Tema Uygulanıyor",
                                    message = step.message,
                                    current = apps.size,
                                    total = apps.size
                                )
                            )
                        }
                    }

                    is InjectionStep.Success -> {
                        val updatedBackup = backupManager.ensureInitialBackup()
                        val cacheBytes = withContext(Dispatchers.IO) { diskCache.cacheSizeBytes() }
                        _uiState.update { state ->
                            state.copy(
                                backupRecord = updatedBackup,
                                diskCacheSizeBytes = cacheBytes,
                                themeAction = ThemeActionState(
                                    title = "Tema Uygulandı",
                                    message = step.message,
                                    current = apps.size,
                                    total = apps.size,
                                    isFinished = true,
                                    isSuccess = true
                                )
                            )
                        }
                    }

                    is InjectionStep.Error -> {
                        _uiState.update { state ->
                            state.copy(
                                themeAction = ThemeActionState(
                                    title = "Uygulama Başarısız",
                                    message = step.message,
                                    isFinished = true,
                                    isSuccess = false
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    fun restoreOriginalTheme() {
        if (actionJob?.isActive == true) return
        actionJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    themeAction = ThemeActionState(
                        title = "Orijinal Geri Yükleniyor",
                        message = "Yedek doğrulanıyor..."
                    )
                )
            }

            themeInjector.restoreOriginal().collect { step ->
                when (step) {
                    is InjectionStep.Progress -> {
                        _uiState.update { state ->
                            state.copy(
                                themeAction = ThemeActionState(
                                    title = "Orijinal Geri Yükleniyor",
                                    message = step.message
                                )
                            )
                        }
                    }

                    is InjectionStep.Success -> {
                        val updatedBackup = backupManager.ensureInitialBackup()
                        val resetConfig = _uiState.value.styleConfig.copy(mode = IconMode.DEFAULT)
                        stylePreferences.save(resetConfig)
                        _uiState.update { state ->
                            state.copy(
                                backupRecord = updatedBackup,
                                styleConfig = resetConfig,
                                themeAction = ThemeActionState(
                                    title = "Geri Yükleme Tamamlandı",
                                    message = step.message,
                                    isFinished = true,
                                    isSuccess = true
                                )
                            )
                        }
                    }

                    is InjectionStep.Error -> {
                        _uiState.update { state ->
                            state.copy(
                                themeAction = ThemeActionState(
                                    title = "Geri Yükleme Hatası",
                                    message = step.message,
                                    isFinished = true,
                                    isSuccess = false
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    fun dismissThemeAction() {
        if (_uiState.value.themeAction?.isFinished == true) {
            _uiState.update { it.copy(themeAction = null) }
        }
    }

    private fun triggerRender(immediate: Boolean) {
        debounceRenderJob?.cancel()
        debounceRenderJob = viewModelScope.launch {
            if (!immediate) {
                delay(80L)
            }
            renderAllApps()
        }
    }

    private fun renderAllApps() {
        renderJob?.cancel()
        renderJob = viewModelScope.launch {
            val snapshotApps = _uiState.value.apps
            val config = _uiState.value.styleConfig
            if (snapshotApps.isEmpty()) return@launch

            _uiState.update { it.copy(isRenderingIcons = true) }

            val (resultMap, elapsedMs) = withContext(Dispatchers.Default) {
                val start = SystemClock.elapsedRealtime()
                val rendered = LinkedHashMap<String, Bitmap>(snapshotApps.size)
                for (app in snapshotApps) {
                    val cached = iconEngine.getCached(app.componentKey, config)
                    if (cached != null && !cached.isRecycled) {
                        rendered[app.componentKey] = cached
                    } else {
                        val drawable = synchronized(rawIconCache) {
                            rawIconCache.getOrPut(app.componentKey) {
                                appRepository.loadAppIcon(app)
                            }
                        }
                        rendered[app.componentKey] = iconEngine.renderIcon(
                            componentKey = app.componentKey,
                            drawable = drawable,
                            config = config
                        )
                    }
                }
                val duration = SystemClock.elapsedRealtime() - start
                rendered to duration
            }

            _uiState.update {
                it.copy(
                    renderedIcons = resultMap,
                    renderDurationMs = elapsedMs,
                    isRenderingIcons = false
                )
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        iconEngine.clearCache()
        rawIconCache.clear()
    }
}
