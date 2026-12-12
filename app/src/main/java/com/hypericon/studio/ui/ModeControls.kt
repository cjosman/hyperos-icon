package com.hypericon.studio.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hypericon.studio.model.IconMode
import com.hypericon.studio.model.IconStyleConfig
import com.hypericon.studio.model.PaletteColor
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun ModeControls(
    styleConfig: IconStyleConfig,
    paletteColors: List<PaletteColor>,
    actionsEnabled: Boolean,
    onModeSelected: (IconMode) -> Unit,
    onHueChanged: (Float) -> Unit,
    onIntensityChanged: (Float) -> Unit,
    onApplyTheme: () -> Unit,
    onRestoreOriginal: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = Color(0xDD17181E),
        tonalElevation = 8.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 4 mode selector row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF232530))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconMode.entries.forEach { mode ->
                    val selected = styleConfig.mode == mode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (selected) Color(0xFF3A3F52) else Color.Transparent
                            )
                            .clickable { onModeSelected(mode) }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = mode.labelTr,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selected) Color.White else Color(0xFFA5ACC0),
                            maxLines = 1
                        )
                    }
                }
            }

            AnimatedVisibility(visible = styleConfig.mode == IconMode.TINTED) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Wallpaper color dots
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Duvar Kağıdı Tonları",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFFCBD0DE)
                        )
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

            // Phase 2 Primary & Secondary Actions: Apply Theme / Restore Original
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onRestoreOriginal,
                    enabled = actionsEnabled,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Restore,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(
                        text = "Orijinali Geri Yükle",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1
                    )
                }

                Button(
                    onClick = onApplyTheme,
                    enabled = actionsEnabled,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1.15f)
                        .height(46.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(
                        text = "Temayı Uygula",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
