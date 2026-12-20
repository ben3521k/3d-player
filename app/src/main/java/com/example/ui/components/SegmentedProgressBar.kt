package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.model.ChapterMarker
import com.example.model.formatTimecode
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.OutlineStrong
import com.example.ui.theme.SurfaceHigh
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.WarmAmber
import kotlin.math.roundToInt

/**
 * Segmented progress & chapter scrubber bar with chapter tick markers
 * and a live hover/drag timecode preview tooltip.
 */
@Composable
fun SegmentedProgressBar(
    positionMs: Long,
    durationMs: Long,
    chapters: List<ChapterMarker>,
    onSeekFraction: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val safeDur = durationMs.coerceAtLeast(1_000L)
    val actualFraction = (positionMs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f)

    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(actualFraction) }
    var trackWidthPx by remember { mutableFloatStateOf(1f) }

    val displayFraction = if (isDragging) dragFraction else actualFraction
    val previewTimeMs = (displayFraction * safeDur).toLong()

    val nearbyChapter = remember(previewTimeMs, chapters) {
        chapters.lastOrNull { it.timeMs <= previewTimeMs }?.title
    }

    val density = LocalDensity.current

    Column(modifier = modifier.fillMaxWidth()) {
        // Floating preview pill while scrubbing
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
        ) {
            if (isDragging) {
                val pillWidthPx = with(density) { 128.dp.toPx() }
                val rawX = (displayFraction * trackWidthPx - pillWidthPx * 0.5f)
                    .coerceIn(0f, (trackWidthPx - pillWidthPx).coerceAtLeast(0f))
                Box(
                    modifier = Modifier
                        .offset { IntOffset(rawX.roundToInt(), 0) }
                        .background(SurfaceHigh, RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    val text = if (!nearbyChapter.isNullOrBlank()) {
                        "${formatTimecode(previewTimeMs)} · $nearbyChapter"
                    } else {
                        formatTimecode(previewTimeMs)
                    }
                    Text(
                        text = text,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextPrimary,
                        maxLines = 1
                    )
                }
            }
        }

        // Interactive segmented track (48dp min touch target height)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .onSizeChanged { trackWidthPx = it.width.toFloat().coerceAtLeast(1f) }
                .pointerInput(safeDur) {
                    detectTapGestures { offset ->
                        val frac = (offset.x / trackWidthPx).coerceIn(0f, 1f)
                        onSeekFraction(frac)
                    }
                }
                .pointerInput(safeDur) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            isDragging = true
                            dragFraction = (offset.x / trackWidthPx).coerceIn(0f, 1f)
                        },
                        onDragEnd = {
                            isDragging = false
                            onSeekFraction(dragFraction)
                        },
                        onDragCancel = {
                            isDragging = false
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            dragFraction = (change.position.x / trackWidthPx).coerceIn(0f, 1f)
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(24.dp)
            ) {
                val trackH = if (isDragging) 7.dp.toPx() else 5.dp.toPx()
                val topY = (size.height - trackH) * 0.5f

                // Background rail
                drawRoundRect(
                    color = OutlineStrong.copy(alpha = 0.55f),
                    topLeft = Offset(0f, topY),
                    size = Size(size.width, trackH),
                    cornerRadius = CornerRadius(trackH * 0.5f)
                )

                // Active progress fill
                val fillW = (size.width * displayFraction).coerceAtLeast(0f)
                if (fillW > 0f) {
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(OpticalCyan.copy(alpha = 0.8f), OpticalCyan)
                        ),
                        topLeft = Offset(0f, topY),
                        size = Size(fillW, trackH),
                        cornerRadius = CornerRadius(trackH * 0.5f)
                    )
                }

                // Chapter divider notch ticks
                chapters.forEach { chapter ->
                    val frac = (chapter.timeMs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f)
                    if (frac in 0.01f..0.99f) {
                        val cx = size.width * frac
                        drawRect(
                            color = ObsidianVoid,
                            topLeft = Offset(cx - 1.5.dp.toPx(), topY - 1.dp.toPx()),
                            size = Size(3.dp.toPx(), trackH + 2.dp.toPx())
                        )
                        drawCircle(
                            color = WarmAmber,
                            radius = 2.5.dp.toPx(),
                            center = Offset(cx, topY - 4.dp.toPx())
                        )
                    }
                }

                // Playhead thumb
                val thumbX = fillW.coerceIn(7.dp.toPx(), (size.width - 7.dp.toPx()).coerceAtLeast(7.dp.toPx()))
                val thumbR = if (isDragging) 8.5.dp.toPx() else 6.5.dp.toPx()
                drawCircle(
                    color = Color.White.copy(alpha = 0.28f),
                    radius = thumbR + 4.dp.toPx(),
                    center = Offset(thumbX, size.height * 0.5f)
                )
                drawCircle(
                    color = OpticalCyan,
                    radius = thumbR,
                    center = Offset(thumbX, size.height * 0.5f)
                )
            }
        }
    }
}
