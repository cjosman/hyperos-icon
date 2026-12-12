package com.hypericon.studio.ui.customize

import android.app.Application
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hypericon.studio.cache.IconDiskCache
import com.hypericon.studio.data.AppRepository
import com.hypericon.studio.data.RootWallpaperProvider
import com.hypericon.studio.data.StylePreferences
import com.hypericon.studio.engine.IconEngine
import com.hypericon.studio.model.IconMode
import com.hypericon.studio.model.IconStyleConfig
import com.hypericon.studio.model.InstalledApp
import com.hypericon.studio.model.PaletteColor
import com.hypericon.studio.packager.ThemePackager
import com.hypericon.studio.packager.ThemeSchemaDetector
import com.hypericon.studio.root.BackupManager
import com.hypericon.studio.root.InjectionStep
import com.hypericon.studio.root.RootLauncherPidProvider
import com.hypericon.studio.root.RootShellManager
import com.hypericon.studio.root.RootStatus
import com.hypericon.studio.root.RootThemeInjector
import com.hypericon.studio.root.SafeModeWatchdog
import com.hypericon.studio.ui.ThemeActionState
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

data class CustomizeUiState(
    val rootStatus: RootStatus = RootStatus.CHECKING,
    val previewApps: List<InstalledApp> = emptyList(),
    val totalAppCount: Int = 0,
    val styleConfig: IconStyleConfig = IconStyleConfig(),
    val renderedIcons: Map<String, Bitmap> = emptyMap(),
    val wallpaperBitmap: Bitmap? = null,
    val paletteColors: List<PaletteColor> = RootWallpaperProvider.DEFAULT_IOS_PALETTE,
    val isEyedropperActive: Boolean = false,
    val statusBannerMessage: String? = null,
    val themeAction: ThemeActionState? = null
)

class CustomizeViewModel(application: Application) : AndroidViewModel(application) {

    private val rootShellManager = RootShellManager()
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
    private var allApps: List<InstalledApp> = emptyList()

    private val _uiState = MutableStateFlow(
        CustomizeUiState(styleConfig = stylePreferences.load())
    )
    val uiState: StateFlow<CustomizeUiState> = _uiState.asStateFlow()

    private var debounceRenderJob: Job? = null
    private var renderJob: Job? = null
    private var actionJob: Job? = null
    private var hasInitialized = false

    init {
        checkRootAndInitialize()
    }

    fun retryRootCheck() {
        hasInitialized = false
        checkRootAndInitialize()
    }

    private fun checkRootAndInitialize() {
        viewModelScope.launch {
            _uiState.update { it.copy(rootStatus = RootStatus.CHECKING) }
            val granted = rootShellManager.isRootGranted()
            _uiState.update {
                it.copy(rootStatus = if (granted) RootStatus.GRANTED else RootStatus.DENIED)
            }
            if (granted && !hasInitialized) {
                hasInitialized = true
                loadInitialData()
            }
        }
    }

    private fun loadInitialData() {
        viewModelScope.launch {
            val apps = appRepository.loadLauncherApps()
            allApps = apps
            _uiState.update {
                it.copy(
                    previewApps = apps.take(16),
                    totalAppCount = apps.size
                )
            }
            triggerPreviewRender(immediate = true)
        }

        viewModelScope.launch {
            val wallpaperData = wallpaperProvider.loadWallpaperData()
            _uiState.update {
                it.copy(
                    wallpaperBitmap = wallpaperData.previewBitmap,
                    paletteColors = wallpaperData.paletteColors
                )
            }
        }

        viewModelScope.launch {
            backupManager.ensureInitialBackup()
        }
    }

    fun updateSystemDarkMode(isDark: Boolean) {
        val current = _uiState.value.styleConfig
        if (current.isSystemDark == isDark) return
        _uiState.update { it.copy(styleConfig = current.copy(isSystemDark = isDark)) }
        if (current.mode == IconMode.AUTO && _uiState.value.previewApps.isNotEmpty()) {
            triggerPreviewRender(immediate = true)
        }
    }

    fun toggleDimWallpaper() {
        val updated = _uiState.value.styleConfig.copy(
            dimWallpaper = !_uiState.value.styleConfig.dimWallpaper
        )
        _uiState.update { it.copy(styleConfig = updated) }
        stylePreferences.save(updated)
    }

    fun selectMode(mode: IconMode) {
        if (_uiState.value.styleConfig.mode == mode) return
        val updated = _uiState.value.styleConfig.copy(mode = mode)
        _uiState.update { it.copy(styleConfig = updated) }
        stylePreferences.save(updated)
        triggerPreviewRender(immediate = true)
    }

    fun updateTintHue(hue: Float) {
        val updated = _uiState.value.styleConfig.copy(
            mode = IconMode.TINTED,
            tintHue = hue.coerceIn(0f, 360f)
        )
        _uiState.update { it.copy(styleConfig = updated) }
        triggerPreviewRender(immediate = false)
    }

    fun updateTintIntensity(intensity: Float) {
        val updated = _uiState.value.styleConfig.copy(
            mode = IconMode.TINTED,
            tintIntensity = intensity.coerceIn(0.15f, 1.0f)
        )
        _uiState.update { it.copy(styleConfig = updated) }
        triggerPreviewRender(immediate = false)
    }

    fun openEyedropper() {
        if (_uiState.value.wallpaperBitmap == null) {
            _uiState.update {
                it.copy(
                    isEyedropperActive = false,
                    statusBannerMessage = "Duvar kağıdı görüntüsü okunamadığı için damlalık açılamadı."
                )
            }
            return
        }
        _uiState.update {
            it.copy(
                isEyedropperActive = true,
                statusBannerMessage = null
            )
        }
    }

    fun onEyedropperSampled(sample: EyedropperSample) {
        val updated = _uiState.value.styleConfig.copy(
            mode = IconMode.TINTED,
            tintHue = sample.tintHue,
            tintIntensity = sample.tintIntensity
        )
        _uiState.update { it.copy(styleConfig = updated) }
        triggerPreviewRender(immediate = false)
    }

    fun confirmEyedropper(sample: EyedropperSample) {
        val updated = _uiState.value.styleConfig.copy(
            mode = IconMode.TINTED,
            tintHue = sample.tintHue,
            tintIntensity = sample.tintIntensity
        )
        _uiState.update {
            it.copy(
                styleConfig = updated,
                isEyedropperActive = false
            )
        }
        stylePreferences.save(updated)
        triggerPreviewRender(immediate = true)
    }

    fun cancelEyedropper() {
        _uiState.update { it.copy(isEyedropperActive = false) }
    }

    fun clearBannerMessage() {
        _uiState.update { it.copy(statusBannerMessage = null) }
    }

    fun applyTheme() {
        if (actionJob?.isActive == true) return
        val apps = allApps
        val config = _uiState.value.styleConfig
        if (apps.isEmpty()) return

        stylePreferences.save(config)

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
                        _uiState.update { state ->
                            state.copy(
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

    fun resetToOriginal() {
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
                        val resetConfig = _uiState.value.styleConfig.copy(mode = IconMode.DEFAULT)
                        stylePreferences.save(resetConfig)
                        _uiState.update { state ->
                            state.copy(
                                styleConfig = resetConfig,
                                themeAction = ThemeActionState(
                                    title = "Sıfırlama Tamamlandı",
                                    message = step.message,
                                    isFinished = true,
                                    isSuccess = true
                                )
                            )
                        }
                        triggerPreviewRender(immediate = true)
                    }

                    is InjectionStep.Error -> {
                        _uiState.update { state ->
                            state.copy(
                                themeAction = ThemeActionState(
                                    title = "Sıfırlama Hatası",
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

    private fun triggerPreviewRender(immediate: Boolean) {
        debounceRenderJob?.cancel()
        debounceRenderJob = viewModelScope.launch {
            if (!immediate) {
                delay(80L)
            }
            renderPreviewIcons()
        }
    }

    private fun renderPreviewIcons() {
        renderJob?.cancel()
        renderJob = viewModelScope.launch {
            val apps = _uiState.value.previewApps
            val config = _uiState.value.styleConfig
            if (apps.isEmpty()) return@launch

            val rendered = withContext(Dispatchers.Default) {
                val map = LinkedHashMap<String, Bitmap>(apps.size)
                for (app in apps) {
                    val cached = iconEngine.getCached(app.componentKey, config)
                    if (cached != null && !cached.isRecycled) {
                        map[app.componentKey] = cached
                    } else {
                        val drawable = synchronized(rawIconCache) {
                            rawIconCache.getOrPut(app.componentKey) {
                                appRepository.loadAppIcon(app)
                            }
                        }
                        map[app.componentKey] = iconEngine.renderIcon(
                            componentKey = app.componentKey,
                            drawable = drawable,
                            config = config
                        )
                    }
                }
                map
            }

            _uiState.update { it.copy(renderedIcons = rendered) }
        }
    }

    override fun onCleared() {
        super.onCleared()
        iconEngine.clearCache()
        rawIconCache.clear()
    }
}
