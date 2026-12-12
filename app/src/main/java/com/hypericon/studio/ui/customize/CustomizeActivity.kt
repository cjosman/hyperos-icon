package com.hypericon.studio.ui.customize

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hypericon.studio.root.RootStatus
import com.hypericon.studio.ui.RootRequiredScreen

private val CustomizeDarkScheme = darkColorScheme(
    primary = Color(0xFF5E9BFF),
    onPrimary = Color(0xFF0A1426),
    secondary = Color(0xFFA78BFA),
    background = Color.Transparent,
    surface = Color(0xD61C1C1E),
    onBackground = Color.White,
    onSurface = Color.White
)

class CustomizeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            MaterialTheme(colorScheme = CustomizeDarkScheme) {
                val viewModel: CustomizeViewModel = viewModel()
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                val systemDark = isSystemInDarkTheme()

                LaunchedEffect(systemDark) {
                    viewModel.updateSystemDarkMode(systemDark)
                }

                when (uiState.rootStatus) {
                    RootStatus.CHECKING, RootStatus.DENIED -> {
                        RootRequiredScreen(
                            status = uiState.rootStatus,
                            onRetry = viewModel::retryRootCheck
                        )
                    }

                    RootStatus.GRANTED -> {
                        CustomizeSheetScreen(
                            uiState = uiState,
                            onToggleDimWallpaper = viewModel::toggleDimWallpaper,
                            onSelectMode = viewModel::selectMode,
                            onHueChanged = viewModel::updateTintHue,
                            onIntensityChanged = viewModel::updateTintIntensity,
                            onOpenEyedropper = viewModel::openEyedropper,
                            onEyedropperSampled = viewModel::onEyedropperSampled,
                            onEyedropperConfirm = viewModel::confirmEyedropper,
                            onEyedropperCancel = viewModel::cancelEyedropper,
                            onClearBanner = viewModel::clearBannerMessage,
                            onApplyTheme = viewModel::applyTheme,
                            onResetOriginal = viewModel::resetToOriginal,
                            onDismissAction = viewModel::dismissThemeAction,
                            onClose = { finish() }
                        )
                    }
                }
            }
        }
    }
}
