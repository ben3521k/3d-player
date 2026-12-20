package com.example.gl

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import com.example.model.StereoCalibration
import com.example.model.ViewingMode
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.WarmAmber
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

/**
 * Clean 2D Canvas stereoscopic fallback renderer used if OpenGL ES is unavailable.
 * Draws animated dual-eye depth spheres and reference grid honoring calibration settings.
 */
@Composable
fun CanvasStereoFallback(
    calibration: StereoCalibration,
    isPlaying: Boolean,
    playbackRate: Float,
    modifier: Modifier = Modifier
) {
    var time by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(isPlaying, playbackRate) {
        while (isPlaying) {
            delay(16L)
            time += 0.016f * playbackRate
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(color = calibration.surroundTheme.color)
        val gapPx = size.width * calibration.eyeGap.coerceIn(0f, 0.14f)
        val isMono = calibration.viewingMode == ViewingMode.MONO
        val panelW = if (isMono) size.width else (size.width - gapPx) * 0.5f

        val panels = if (isMono) listOf(0f to 0) else listOf(
            0f to if (calibration.viewingMode == ViewingMode.CROSS_EYED) 1 else 0,
            (panelW + gapPx) to if (calibration.viewingMode == ViewingMode.CROSS_EYED) 0 else 1
        )

        panels.forEach { (startX, eyeIdx) ->
            val eyeSign = if (eyeIdx == 0) -1f else 1f
            clipRect(left = startX, top = 0f, right = startX + panelW, bottom = size.height) {
                val center = Offset(
                    x = startX + panelW * 0.5f + eyeSign * calibration.parallax * panelW,
                    y = size.height * 0.5f + eyeSign * calibration.verticalOffset * size.height
                )

                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF102238), calibration.surroundTheme.color),
                        center = center,
                        radius = panelW * 0.7f
                    ),
                    topLeft = Offset(startX, 0f),
                    size = Size(panelW, size.height)
                )

                // Concentric tunnel rings
                for (i in 1..6) {
                    val phase = ((i / 6f + time * 0.18f) % 1f)
                    val radius = phase * panelW * 0.45f * calibration.eyeScale
                    drawCircle(
                        color = OpticalCyan.copy(alpha = (1f - phase) * 0.45f),
                        radius = radius,
                        center = Offset(center.x + eyeSign * phase * 18f, center.y),
                        style = Stroke(width = 2f)
                    )
                }

                // Floating binocular orbs
                for (i in 0..4) {
                    val angle = time * 0.6f + i * 1.25f
                    val depth = 0.6f + (i % 3) * 0.35f
                    val ox = center.x + cos(angle) * panelW * 0.24f + eyeSign * (14f / depth)
                    val oy = center.y + sin(angle * 1.3f) * size.height * 0.20f
                    val orbR = (panelW * 0.055f / depth) * calibration.eyeScale
                    val orbColor = if (i % 2 == 0) OpticalCyan else WarmAmber
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(orbColor, orbColor.copy(alpha = 0.1f)),
                            center = Offset(ox, oy),
                            radius = orbR * 1.6f
                        ),
                        radius = orbR,
                        center = Offset(ox, oy)
                    )
                }
            }
        }
    }
}
