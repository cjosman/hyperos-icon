package com.hypericon.studio

import android.content.Intent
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
import com.hypericon.studio.ui.MainViewModel
import com.hypericon.studio.ui.PreviewScreen
import com.hypericon.studio.ui.RootRequiredScreen
import com.hypericon.studio.ui.customize.CustomizeActivity

private val HyperIconColorScheme = darkColorScheme(
    primary = Color(0xFF5E9BFF),
    onPrimary = Color(0xFF0A1426),
    secondary = Color(0xFFA78BFA),
    background = Color(0xFF0E1015),
    surface = Color(0xFF171922),
    onBackground = Color.White,
    onSurface = Color.White
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = HyperIconColorScheme) {
                val viewModel: MainViewModel = viewModel()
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
                        PreviewScreen(
                            uiState = uiState,
                            onSearchQueryChanged = viewModel::updateSearchQuery,
                            onModeSelected = viewModel::selectMode,
                            onHueChanged = viewModel::updateTintHue,
                            onIntensityChanged = viewModel::updateTintIntensity,
                            onApplyTheme = viewModel::applyCurrentTheme,
                            onRestoreOriginal = viewModel::restoreOriginalTheme,
                            onDismissThemeAction = viewModel::dismissThemeAction,
                            onOpenCustomizeSheet = {
                                startActivity(Intent(this@MainActivity, CustomizeActivity::class.java))
                            },
                            onOpenDiagnostics = { viewModel.setDiagnosticsOpen(true) },
                            onDismissDiagnostics = { viewModel.setDiagnosticsOpen(false) },
                            onClearDiskCache = viewModel::clearDiskCache,
                            onToggleIncrementalPatch = viewModel::setIncrementalPatchEnabled,
                            onRescanDiagnostics = viewModel::rescanDiagnostics
                        )
                    }
                }
            }
        }
    }
}
