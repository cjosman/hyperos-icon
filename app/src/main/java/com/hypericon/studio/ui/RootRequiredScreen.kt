package com.hypericon.studio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hypericon.studio.root.RootStatus

@Composable
fun RootRequiredScreen(
    status: RootStatus,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF14151B), Color(0xFF0A0B0F))
                )
            )
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = Color(0xFF1C1E26),
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(
                            if (status == RootStatus.CHECKING) {
                                Color(0xFF2B3548)
                            } else {
                                Color(0xFF3E2228)
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (status == RootStatus.CHECKING) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(32.dp),
                            strokeWidth = 3.dp,
                            color = Color(0xFF5E9BFF)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.AdminPanelSettings,
                            contentDescription = "Root erişimi gerekli",
                            tint = Color(0xFFFF6B7A),
                            modifier = Modifier.size(38.dp)
                        )
                    }
                }

                Text(
                    text = if (status == RootStatus.CHECKING) {
                        "Root Erişimi Doğrulanıyor..."
                    } else {
                        "Root Erişimi Gerekli"
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = if (status == RootStatus.CHECKING) {
                        "APatch, KernelSU veya Magisk üzerinden root yetkisi kontrol ediliyor."
                    } else {
                        "HyperIcon Studio yalnızca rootlu HyperOS cihazlarda çalışır. Lütfen APatch, KernelSU veya Magisk yöneticisinden bu uygulama için root izni verip tekrar deneyin."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFB5BAC9),
                    textAlign = TextAlign.Center
                )

                if (status == RootStatus.DENIED) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Button(
                        onClick = onRetry,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                            text = "Tekrar Dene",
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}
