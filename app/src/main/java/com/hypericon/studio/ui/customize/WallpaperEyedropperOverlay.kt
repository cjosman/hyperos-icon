package com.hypericon.studio.ui.customize

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

@Composable
fun WallpaperEyedropperOverlay(
    wallpaperBitmap: Bitmap,
    onSampleChanged: (EyedropperSample) -> Unit,
    onConfirm: (EyedropperSample) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var touchOffset by remember { mutableStateOf<Offset?>(null) }
    var currentSample by remember { mutableStateOf<EyedropperSample?>(null) }

    val imageBitmap = remember(wallpaperBitmap) { wallpaperBitmap.asImageBitmap() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { size ->
                containerSize = size
                if (touchOffset == null && size.width > 0 && size.height > 0) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    touchOffset = center
                    val initial = EyedropperSampler.sampleAt(
                        bitmap = wallpaperBitmap,
                        touchX = center.x,
                        touchY = center.y,
                        viewWidth = size.width.toFloat(),
                        viewHeight = size.height.toFloat()
                    )
                    currentSample = initial
                    onSampleChanged(initial)
                }
            }
            .pointerInput(wallpaperBitmap, containerSize) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var lastSample: EyedropperSample? = null

                    fun handleOffset(pos: Offset) {
                        val clamped = Offset(
                            pos.x.coerceIn(0f, containerSize.width.toFloat().coerceAtLeast(1f)),
                            pos.y.coerceIn(0f, containerSize.height.toFloat().coerceAtLeast(1f))
                        )
                        touchOffset = clamped
                        val sample = EyedropperSampler.sampleAt(
                            bitmap = wallpaperBitmap,
                            touchX = clamped.x,
                            touchY = clamped.y,
                            viewWidth = containerSize.width.toFloat(),
                            viewHeight = containerSize.height.toFloat()
                        )
                        currentSample = sample
                        lastSample = sample
                        onSampleChanged(sample)
                    }

                    handleOffset(down.position)
                    down.consume()

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        if (!change.pressed) {
                            change.consume()
                            lastSample?.let { onConfirm(it) }
                            break
                        }
                        handleOffset(change.position)
                        change.consume()
                    }
                }
            }
    ) {
        Image(
            bitmap = imageBitmap,
            contentDescription = "Duvar kağıdı renk damlalığı",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        // Magnifier loupe ring drawn above the finger + crosshair dot at exact touch point
        val pos = touchOffset
        val sample = currentSample
        if (pos != null && sample != null) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val sampledColor = Color(sample.argb)
                val loupeRadius = 42.dp.toPx()
                val loupeCenterY = (pos.y - 84.dp.toPx()).coerceAtLeast(loupeRadius + 88.dp.toPx())
                val loupeCenter = Offset(
                    x = pos.x.coerceIn(loupeRadius + 12.dp.toPx(), size.width - loupeRadius - 12.dp.toPx()),
                    y = loupeCenterY
                )

                // Subtle connector line
                drawLine(
                    color = Color.White.copy(alpha = 0.65f),
                    start = pos,
                    end = Offset(loupeCenter.x, loupeCenter.y + loupeRadius),
                    strokeWidth = 2.dp.toPx()
                )

                // Exact touch crosshair
                drawCircle(
                    color = Color.Black.copy(alpha = 0.6f),
                    radius = 9.dp.toPx(),
                    center = pos,
                    style = Stroke(width = 3.dp.toPx())
                )
                drawCircle(
                    color = Color.White,
                    radius = 7.dp.toPx(),
                    center = pos,
                    style = Stroke(width = 2.dp.toPx())
                )

                // Loupe outer shadow ring
                drawCircle(
                    color = Color.Black.copy(alpha = 0.45f),
                    radius = loupeRadius + 4.dp.toPx(),
                    center = loupeCenter
                )
                // Sampled color fill
                drawCircle(
                    color = sampledColor,
                    radius = loupeRadius,
                    center = loupeCenter
                )
                // Crisp iOS white outer bezel
                drawCircle(
                    color = Color.White,
                    radius = loupeRadius,
                    center = loupeCenter,
                    style = Stroke(width = 4.dp.toPx())
                )
            }
        }

        // Top floating toolbar
        Surface(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = Color(0xD61C1C1E)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TextButton(onClick = onCancel) {
                    Text("İptal", color = Color(0xFFD0D5E4))
                }
                Text(
                    text = "Renk seçmek için sürükleyin",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White
                )
                Button(
                    onClick = { currentSample?.let(onConfirm) ?: onCancel() },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Seç")
                }
            }
        }
    }
}
