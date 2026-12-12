package com.hypericon.studio.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hypericon.studio.model.BackupRecord
import com.hypericon.studio.model.BackupState
import com.hypericon.studio.model.BackupStatus
import com.hypericon.studio.model.ThemeInspectionReport
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiagnosticsSheet(
    report: ThemeInspectionReport?,
    backupRecord: BackupRecord?,
    wallpaperSource: String,
    diskCacheSizeBytes: Long,
    incrementalPatchEnabled: Boolean,
    isInspecting: Boolean,
    onClearDiskCache: () -> Unit,
    onToggleIncrementalPatch: (Boolean) -> Unit,
    onRescan: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF181A22),
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column {
                Text(
                    text = "Sistem Analizi ve Önbellek",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
                Text(
                    text = "HyperOS teşhis raporu • Duvar kağıdı: $wallpaperSource",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF9EA5B8)
                )
            }

            BackupSummaryCard(backupRecord = backupRecord)

            // Phase 5: Disk Cache & Incremental Patch Controls
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF21242F)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "Disk Önbelleği",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                            Text(
                                text = formatCacheSize(diskCacheSizeBytes),
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFA6ACBE)
                            )
                        }
                        OutlinedButton(
                            onClick = onClearDiskCache,
                            enabled = diskCacheSizeBytes > 0L,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Önbelleği Temizle", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "Yeni Uygulama Artımlı Yaması",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                            Text(
                                text = "Yeni kurulan veya güncellenen uygulamaların simgelerini otomatik yamar.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFA6ACBE)
                            )
                        }
                        Switch(
                            checked = incrementalPatchEnabled,
                            onCheckedChange = onToggleIncrementalPatch
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        val text = report?.markdownReport ?: return@Button
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("HyperOS Theme Spec", text))
                        copied = true
                    },
                    enabled = report != null && !isInspecting,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(if (copied) "Kopyalandı" else "Raporu Kopyala")
                }

                OutlinedButton(
                    onClick = {
                        copied = false
                        onRescan()
                    },
                    enabled = !isInspecting,
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Yeniden Tara")
                }
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 160.dp, max = 320.dp),
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF0E1015)
            ) {
                if (isInspecting) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(28.dp),
                                strokeWidth = 2.5.dp
                            )
                            Text(
                                text = "HyperOS tema dizini ve ayarlar taranıyor...",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF9EA5B8)
                            )
                        }
                    }
                } else {
                    SelectionContainer {
                        Text(
                            text = report?.markdownReport ?: "Rapor henüz oluşturulmadı.",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            color = Color(0xFFD5DCEF),
                            modifier = Modifier
                                .verticalScroll(rememberScrollState())
                                .padding(14.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BackupSummaryCard(backupRecord: BackupRecord?) {
    val isReady = backupRecord?.isReadyForInjection == true
    val badgeColor = when {
        isReady -> Color(0xFF1E3A2F)
        backupRecord?.status == BackupStatus.FAILED -> Color(0xFF3E2228)
        else -> Color(0xFF252834)
    }
    val badgeTextColor = when {
        isReady -> Color(0xFF5CE09B)
        backupRecord?.status == BackupStatus.FAILED -> Color(0xFFFF7A85)
        else -> Color(0xFFB5BAC9)
    }
    val statusTitle = when {
        backupRecord == null -> "Yedek Kontrol Ediliyor..."
        backupRecord.status == BackupStatus.FAILED -> "Yedekleme Hatası"
        backupRecord.backupState == BackupState.ORIGINAL_ABSENT ->
            "Orijinal Durum: Stok Tema"
        backupRecord.status == BackupStatus.CREATED ->
            "İlk Yedek Oluşturuldu"
        else -> "Orijinal Yedek Korunuyor"
    }
    val pillLabel = when {
        backupRecord == null -> "Kontrol"
        backupRecord.backupState == BackupState.ORIGINAL_ABSENT -> "Stok Tema"
        backupRecord.sizeBytes > 0L -> "${backupRecord.sizeBytes / 1024} KB"
        else -> "Hazır"
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF21242F)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.VerifiedUser,
                    contentDescription = null,
                    tint = badgeTextColor,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = statusTitle,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
                Spacer(modifier = Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .background(badgeColor, RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = pillLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeTextColor
                    )
                }
            }

            if (backupRecord != null) {
                Text(
                    text = backupRecord.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFB7BDD0)
                )
                if (!backupRecord.sha256.isNullOrBlank()) {
                    Text(
                        text = "SHA-256: ${backupRecord.sha256.take(24)}…",
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF8BE2B2)
                    )
                }
            }
        }
    }
}

private fun formatCacheSize(bytes: Long): String {
    if (bytes <= 0L) return "0 KB (Boş)"
    val kb = bytes / 1024.0
    return if (kb < 1024.0) {
        String.format(Locale.US, "%.1f KB", kb)
    } else {
        String.format(Locale.US, "%.2f MB", kb / 1024.0)
    }
}
