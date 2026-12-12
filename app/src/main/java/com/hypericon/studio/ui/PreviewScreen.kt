package com.hypericon.studio.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hypericon.studio.model.IconMode
import com.hypericon.studio.model.InstalledApp

@Composable
fun PreviewScreen(
    uiState: MainUiState,
    onSearchQueryChanged: (String) -> Unit,
    onModeSelected: (IconMode) -> Unit,
    onHueChanged: (Float) -> Unit,
    onIntensityChanged: (Float) -> Unit,
    onApplyTheme: () -> Unit,
    onRestoreOriginal: () -> Unit,
    onDismissThemeAction: () -> Unit,
    onOpenCustomizeSheet: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onDismissDiagnostics: () -> Unit,
    onClearDiskCache: () -> Unit,
    onToggleIncrementalPatch: (Boolean) -> Unit,
    onRescanDiagnostics: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showRestoreConfirm by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        WallpaperBackdrop(wallpaperBitmap = uiState.wallpaperBitmap)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            TopHeaderBar(
                onOpenCustomizeSheet = onOpenCustomizeSheet,
                onOpenDiagnostics = onOpenDiagnostics
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = onSearchQueryChanged,
                    placeholder = {
                        Text(
                            text = "Uygulama ara...",
                            color = Color(0xFFB6BCD0)
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Ara",
                            tint = Color(0xFFB6BCD0)
                        )
                    },
                    trailingIcon = {
                        if (uiState.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChanged("") }) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Temizle",
                                    tint = Color(0xFFB6BCD0)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color(0x99171922),
                        unfocusedContainerColor = Color(0x88171922),
                        focusedBorderColor = Color(0xFF5E9BFF),
                        unfocusedBorderColor = Color(0x44FFFFFF),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${uiState.filteredApps.size} uygulama",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFFE0E4F0)
                    )
                    Text(
                        text = if (uiState.isRenderingIcons) {
                            "Simgeler işleniyor..."
                        } else {
                            "İşleme süresi: ${uiState.renderDurationMs} ms"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFFD0D6E6)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (uiState.isLoadingApps) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = Color.White)
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(4),
                        contentPadding = PaddingValues(
                            horizontal = 14.dp,
                            vertical = 10.dp
                        ),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(
                            items = uiState.filteredApps,
                            key = { it.componentKey }
                        ) { app ->
                            AppIconCell(
                                app = app,
                                bitmap = uiState.renderedIcons[app.componentKey]
                            )
                        }
                    }
                }
            }

            ModeControls(
                styleConfig = uiState.styleConfig,
                paletteColors = uiState.paletteColors,
                actionsEnabled = uiState.apps.isNotEmpty() && uiState.themeAction == null,
                onModeSelected = onModeSelected,
                onHueChanged = onHueChanged,
                onIntensityChanged = onIntensityChanged,
                onApplyTheme = onApplyTheme,
                onRestoreOriginal = { showRestoreConfirm = true }
            )
        }

        if (uiState.isDiagnosticsOpen) {
            DiagnosticsSheet(
                report = uiState.inspectionReport,
                backupRecord = uiState.backupRecord,
                wallpaperSource = uiState.wallpaperSource,
                diskCacheSizeBytes = uiState.diskCacheSizeBytes,
                incrementalPatchEnabled = uiState.incrementalPatchEnabled,
                isInspecting = uiState.isInspecting,
                onClearDiskCache = onClearDiskCache,
                onToggleIncrementalPatch = onToggleIncrementalPatch,
                onRescan = onRescanDiagnostics,
                onDismiss = onDismissDiagnostics
            )
        }

        if (showRestoreConfirm) {
            AlertDialog(
                onDismissRequest = { showRestoreConfirm = false },
                containerColor = Color(0xFF1C1F2A),
                titleContentColor = Color.White,
                textContentColor = Color(0xFFD0D6E6),
                title = { Text("Orijinal Simgeleri Geri Yükle") },
                text = {
                    Text(
                        "Sistem simge teması orijinal durumuna döndürülecek, simge önbellekleri temizlenecek ve HyperOS başlatıcısı yenilenecek. Devam edilsin mi?"
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showRestoreConfirm = false
                            onRestoreOriginal()
                        }
                    ) {
                        Text("Geri Yükle")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showRestoreConfirm = false }) {
                        Text("Vazgeç")
                    }
                }
            )
        }

        val activeAction = uiState.themeAction
        if (activeAction != null) {
            ThemeActionProgressDialog(
                state = activeAction,
                onDismiss = onDismissThemeAction
            )
        }
    }
}

@Composable
private fun ThemeActionProgressDialog(
    state: ThemeActionState,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (state.isFinished) onDismiss() },
        containerColor = Color(0xFF1B1E28),
        titleContentColor = Color.White,
        textContentColor = Color(0xFFD5DCEF),
        icon = {
            when {
                !state.isFinished -> CircularProgressIndicator(
                    modifier = Modifier.size(28.dp),
                    strokeWidth = 3.dp
                )
                state.isSuccess -> Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = Color(0xFF4ADE80),
                    modifier = Modifier.size(32.dp)
                )
                else -> Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = Color(0xFFFF6B7A),
                    modifier = Modifier.size(32.dp)
                )
            }
        },
        title = {
            Text(
                text = state.title,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(text = state.message)
                if (!state.isFinished && state.total > 0) {
                    val fraction = (state.current.toFloat() / state.total.toFloat()).coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (state.currentAppLabel.isNotBlank()) {
                        Text(
                            text = state.currentAppLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF9EA5B8),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (state.isFinished) {
                Button(onClick = onDismiss) {
                    Text("Tamam")
                }
            }
        }
    )
}

@Composable
private fun WallpaperBackdrop(wallpaperBitmap: Bitmap?) {
    if (wallpaperBitmap != null && !wallpaperBitmap.isRecycled) {
        val imageBitmap = remember(wallpaperBitmap) { wallpaperBitmap.asImageBitmap() }
        Image(
            bitmap = imageBitmap,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .blur(14.dp)
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0x660B0D12))
        )
    } else {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF1D2438),
                            Color(0xFF121521),
                            Color(0xFF0A0C12)
                        )
                    )
                )
        )
    }
}

@Composable
private fun TopHeaderBar(
    onOpenCustomizeSheet: () -> Unit,
    onOpenDiagnostics: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "HyperIcon Studio",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color(0xCC1B3A2C)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF4ADE80))
                    )
                    Text(
                        text = "Root Aktif",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF86EFAC)
                    )
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                onClick = onOpenCustomizeSheet,
                shape = RoundedCornerShape(999.dp),
                color = Color(0xCC26334D)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = "iOS Paneli",
                        tint = Color(0xFF9EC5FF),
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "iOS Paneli",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1
                    )
                }
            }

            Surface(
                onClick = onOpenDiagnostics,
                shape = RoundedCornerShape(999.dp),
                color = Color(0xCC1D202B)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Analytics,
                        contentDescription = "Sistem Analizi",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Analiz",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun AppIconCell(
    app: InstalledApp,
    bitmap: Bitmap?
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        if (bitmap != null && !bitmap.isRecycled) {
            val img = remember(bitmap) { bitmap.asImageBitmap() }
            Image(
                bitmap = img,
                contentDescription = app.label,
                modifier = Modifier.size(62.dp)
            )
        } else {
            Box(
                modifier = Modifier
                    .size(62.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0x55222530))
            )
        }

        Text(
            text = app.label,
            style = TextStyle(
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White,
                shadow = Shadow(
                    color = Color(0xCC000000),
                    blurRadius = 6f
                )
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
