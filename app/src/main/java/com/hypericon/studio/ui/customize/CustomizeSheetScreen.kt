package com.hypericon.studio.ui.customize

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hypericon.studio.model.IconMode
import com.hypericon.studio.model.IconStyleConfig
import com.hypericon.studio.model.InstalledApp
import com.hypericon.studio.model.PaletteColor
import com.hypericon.studio.ui.ThemeActionState
import kotlin.math.abs
import kotlin.math.roundToInt

private data class ModeCardSpec(
    val mode: IconMode,
    val label: String
)

private val IOS_MODE_CARDS = listOf(
    ModeCardSpec(IconMode.AUTO, "Otomatik"),
    ModeCardSpec(IconMode.DARK, "Koyu"),
    ModeCardSpec(IconMode.DEFAULT, "Açık"),
    ModeCardSpec(IconMode.TINTED, "Renkli")
)

@Composable
fun CustomizeSheetScreen(
    uiState: CustomizeUiState,
    onToggleDimWallpaper: () -> Unit,
    onSelectMode: (IconMode) -> Unit,
    onHueChanged: (Float) -> Unit,
    onIntensityChanged: (Float) -> Unit,
    onOpenEyedropper: () -> Unit,
    onEyedropperSampled: (EyedropperSample) -> Unit,
    onEyedropperConfirm: (EyedropperSample) -> Unit,
    onEyedropperCancel: () -> Unit,
    onClearBanner: () -> Unit,
    onApplyTheme: () -> Unit,
    onResetOriginal: () -> Unit,
    onDismissAction: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showResetConfirm by remember { mutableStateOf(false) }

    val dimOverlayColor by animateColorAsState(
        targetValue = if (uiState.styleConfig.dimWallpaper) {
            Color.Black.copy(alpha = 0.32f)
        } else {
            Color.Transparent
        },
        label = "wallpaperDim"
    )

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(dimOverlayColor)
        )

        if (uiState.isEyedropperActive && uiState.wallpaperBitmap != null) {
            WallpaperEyedropperOverlay(
                wallpaperBitmap = uiState.wallpaperBitmap,
                onSampleChanged = onEyedropperSampled,
                onConfirm = onEyedropperConfirm,
                onCancel = onEyedropperCancel
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
            ) {
                AnimatedVisibility(
                    visible = uiState.statusBannerMessage != null,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xE62B2327)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = uiState.statusBannerMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFFFD6DC),
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onClearBanner) {
                                Text("Tamam", color = Color.White)
                            }
                        }
                    }
                }

                // Top 4x4 home screen preview simulation
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(4),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(
                            items = uiState.previewApps,
                            key = { it.componentKey }
                        ) { app ->
                            HomePreviewIconCell(
                                app = app,
                                bitmap = uiState.renderedIcons[app.componentKey]
                            )
                        }
                    }
                }

                // Bottom iOS Frosted Glass Sheet
                IosCustomizeBottomSheet(
                    styleConfig = uiState.styleConfig,
                    paletteColors = uiState.paletteColors,
                    actionsEnabled = uiState.totalAppCount > 0 && uiState.themeAction == null,
                    onToggleDimWallpaper = onToggleDimWallpaper,
                    onSelectMode = onSelectMode,
                    onHueChanged = onHueChanged,
                    onIntensityChanged = onIntensityChanged,
                    onOpenEyedropper = onOpenEyedropper,
                    onApplyTheme = onApplyTheme,
                    onResetClick = { showResetConfirm = true },
                    onClose = onClose
                )
            }
        }

        if (showResetConfirm) {
            AlertDialog(
                onDismissRequest = { showResetConfirm = false },
                containerColor = Color(0xFF1C1F2A),
                titleContentColor = Color.White,
                textContentColor = Color(0xFFD0D6E6),
                title = { Text("Orijinal Simgelere Sıfırla") },
                text = {
                    Text(
                        "Sistem simge teması orijinal durumuna döndürülecek ve başlatıcı yenilenecek. Devam edilsin mi?"
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showResetConfirm = false
                            onResetOriginal()
                        }
                    ) {
                        Text("Sıfırla")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showResetConfirm = false }) {
                        Text("Vazgeç")
                    }
                }
            )
        }

        val action = uiState.themeAction
        if (action != null) {
            CustomizeActionDialog(
                state = action,
                onDismiss = onDismissAction
            )
        }
    }
}

@Composable
private fun IosCustomizeBottomSheet(
    styleConfig: IconStyleConfig,
    paletteColors: List<PaletteColor>,
    actionsEnabled: Boolean,
    onToggleDimWallpaper: () -> Unit,
    onSelectMode: (IconMode) -> Unit,
    onHueChanged: (Float) -> Unit,
    onIntensityChanged: (Float) -> Unit,
    onOpenEyedropper: () -> Unit,
    onApplyTheme: () -> Unit,
    onResetClick: () -> Unit,
    onClose: () -> Unit
) {
    val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = sheetShape,
        color = Color(0xD61C1C1E),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top control row: only wallpaper dim toggle (left) and close X button (right)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    onClick = onToggleDimWallpaper,
                    shape = CircleShape,
                    color = if (styleConfig.dimWallpaper) {
                        Color(0xFF3E4B68)
                    } else {
                        Color(0xFF2C2C30)
                    }
                ) {
                    Icon(
                        imageVector = if (styleConfig.dimWallpaper) {
                            Icons.Rounded.DarkMode
                        } else {
                            Icons.Rounded.WbSunny
                        },
                        contentDescription = "Duvar kağıdını karart",
                        tint = if (styleConfig.dimWallpaper) Color(0xFF9EC5FF) else Color.White,
                        modifier = Modifier.padding(10.dp).size(20.dp)
                    )
                }

                Surface(
                    onClick = onClose,
                    shape = CircleShape,
                    color = Color(0xFF2C2C30)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Kapat",
                        tint = Color.White,
                        modifier = Modifier.padding(10.dp).size(20.dp)
                    )
                }
            }

            // 4 Mode Cards (Auto, Dark, Light, Tinted)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IOS_MODE_CARDS.forEach { card ->
                    val selected = styleConfig.mode == card.mode
                    ModePreviewCard(
                        spec = card,
                        tintHue = styleConfig.tintHue,
                        selected = selected,
                        onClick = { onSelectMode(card.mode) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Tinted controls (palette swatches + eyedropper + Hue & Intensity sliders)
            AnimatedVisibility(visible = styleConfig.mode == IconMode.TINTED) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            paletteColors.forEach { swatch ->
                                val diff = abs(swatch.hue - styleConfig.tintHue)
                                val isActive = minOf(diff, 360f - diff) < 10f
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(Color(swatch.argb))
                                        .border(
                                            width = if (isActive) 2.5.dp else 1.dp,
                                            color = if (isActive) Color.White else Color.White.copy(alpha = 0.25f),
                                            shape = CircleShape
                                        )
                                        .clickable { onHueChanged(swatch.hue) }
                                )
                            }
                        }

                        Surface(
                            onClick = onOpenEyedropper,
                            shape = CircleShape,
                            color = Color(0xFF32343C)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Colorize,
                                contentDescription = "Duvar kağıdından renk seç",
                                tint = Color.White,
                                modifier = Modifier.padding(8.dp).size(20.dp)
                            )
                        }
                    }

                    // Rainbow Hue slider
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Ton",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFCBD0DE)
                            )
                            Text(
                                text = "${styleConfig.tintHue.roundToInt()}°",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF9EA5B8)
                            )
                        }
                        Box(contentAlignment = Alignment.Center) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(
                                        Brush.horizontalGradient(
                                            colors = listOf(
                                                Color.hsv(0f, 0.9f, 1f),
                                                Color.hsv(60f, 0.9f, 1f),
                                                Color.hsv(120f, 0.9f, 1f),
                                                Color.hsv(180f, 0.9f, 1f),
                                                Color.hsv(240f, 0.9f, 1f),
                                                Color.hsv(300f, 0.9f, 1f),
                                                Color.hsv(360f, 0.9f, 1f)
                                            )
                                        )
                                    )
                            )
                            Slider(
                                value = styleConfig.tintHue,
                                onValueChange = onHueChanged,
                                valueRange = 0f..360f,
                                colors = SliderDefaults.colors(
                                    thumbColor = Color.White,
                                    activeTrackColor = Color.Transparent,
                                    inactiveTrackColor = Color.Transparent
                                )
                            )
                        }
                    }

                    // Intensity slider
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Yoğunluk",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFCBD0DE)
                            )
                            Text(
                                text = "%${(styleConfig.tintIntensity * 100).roundToInt()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF9EA5B8)
                            )
                        }
                        val activeTint = Color.hsv(styleConfig.tintHue, 0.8f, 1f)
                        Slider(
                            value = styleConfig.tintIntensity,
                            onValueChange = onIntensityChanged,
                            valueRange = 0.15f..1.0f,
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = activeTint,
                                inactiveTrackColor = Color(0xFF343744)
                            )
                        )
                    }
                }
            }

            // Bottom action row: Reset & Apply
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onResetClick,
                    enabled = actionsEnabled,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(0.9f)
                        .height(46.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Restore,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(
                        text = "Sıfırla",
                        style = MaterialTheme.typography.labelMedium
                    )
                }

                Button(
                    onClick = onApplyTheme,
                    enabled = actionsEnabled,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1.3f)
                        .height(46.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(
                        text = "Uygula",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun ModePreviewCard(
    spec: ModeCardSpec,
    tintHue: Float,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor = if (selected) Color(0xFF333642) else Color(0xFF25262C)
    val borderColor = if (selected) Color.White.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.10f)

    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = bgColor,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            MiniModeGlyph(mode = spec.mode, tintHue = tintHue)
            Text(
                text = spec.label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) Color.White else Color(0xFFB3B7C5),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun MiniModeGlyph(mode: IconMode, tintHue: Float) {
    val shape = RoundedCornerShape(9.dp)
    when (mode) {
        IconMode.AUTO -> {
            Row(
                modifier = Modifier
                    .size(30.dp)
                    .clip(shape)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .background(Color(0xFFF2F2F7))
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .background(Color(0xFF1C1C1E))
                )
            }
        }

        IconMode.DARK -> {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(shape)
                    .background(Brush.verticalGradient(listOf(Color(0xFF2B2B30), Color(0xFF141417)))),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF5E9BFF))
                )
            }
        }

        IconMode.DEFAULT -> {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(shape)
                    .background(Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFE5E5EA)))),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF0A84FF))
                )
            }
        }

        IconMode.TINTED -> {
            val tintColor = Color.hsv(tintHue.coerceIn(0f, 360f), 0.85f, 1f)
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(shape)
                    .background(Color(0xFF1B1C20)),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(13.dp)
                        .clip(CircleShape)
                        .background(tintColor)
                )
            }
        }
    }
}

@Composable
private fun HomePreviewIconCell(
    app: InstalledApp,
    bitmap: Bitmap?
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        if (bitmap != null && !bitmap.isRecycled) {
            val img = remember(bitmap) { bitmap.asImageBitmap() }
            Image(
                bitmap = img,
                contentDescription = app.label,
                modifier = Modifier.size(58.dp)
            )
        } else {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0x55222530))
            )
        }

        Text(
            text = app.label,
            style = TextStyle(
                fontSize = 11.sp,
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

@Composable
private fun CustomizeActionDialog(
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
            Text(text = state.title, fontWeight = FontWeight.SemiBold)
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
