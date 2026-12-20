package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.StereoCalibration
import com.example.model.ViewingMode
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.SurfaceBase
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarmAmber

/**
 * Toggleable free-viewing calibration overlay.
 * Renders top and bottom alignment reticles / fusion markers so eyes can easily
 * converge (Cross-Eyed) or diverge (Parallel) into 3 panels where the center locks in 3D.
 */
@Composable
fun FusionOverlay(
    calibration: StereoCalibration,
    showInstructions: Boolean = true,
    modifier: Modifier = Modifier
) {
    val isStereoSplit = calibration.viewingMode == ViewingMode.PARALLEL ||
        calibration.viewingMode == ViewingMode.CROSS_EYED

    Box(modifier = modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)

            if (isStereoSplit) {
                val gapPx = w * calibration.eyeGap.coerceIn(0f, 0.14f)
                val panelW = (w - gapPx) * 0.5f
                val leftCenterX = panelW * 0.5f
                val rightCenterX = panelW + gapPx + panelW * 0.5f
                val midX = w * 0.5f

                // Subtle center divider guideline
                drawLine(
                    color = OutlineSubtle.copy(alpha = 0.85f),
                    start = Offset(midX, 0f),
                    end = Offset(midX, h),
                    strokeWidth = 1.5f,
                    pathEffect = dash
                )

                // Horizon tick line across both eyes for vertical alignment verification
                val horizonY = h * 0.5f
                drawLine(
                    color = OpticalCyan.copy(alpha = 0.22f),
                    start = Offset(12f, horizonY),
                    end = Offset(panelW - 12f, horizonY),
                    strokeWidth = 1f,
                    pathEffect = dash
                )
                drawLine(
                    color = WarmAmber.copy(alpha = 0.22f),
                    start = Offset(panelW + gapPx + 12f, horizonY),
                    end = Offset(w - 12f, horizonY),
                    strokeWidth = 1f,
                    pathEffect = dash
                )

                // Top & bottom fusion target circles (merge these into 1 centered dot!)
                val topY = h * 0.13f
                val botY = h * 0.87f
                val targetR = 11.dp.toPx().coerceAtLeast(10f)

                listOf(leftCenterX to OpticalCyan, rightCenterX to WarmAmber).forEach { (cx, col) ->
                    listOf(topY, botY).forEach { cy ->
                        // Outer precision ring
                        drawCircle(
                            color = col.copy(alpha = 0.90f),
                            radius = targetR,
                            center = Offset(cx, cy),
                            style = Stroke(width = 2.2f)
                        )
                        // Center lock dot
                        drawCircle(
                            color = col,
                            radius = 3.5f,
                            center = Offset(cx, cy)
                        )
                        // Crosshair ticks
                        val tick = targetR + 6f
                        drawLine(
                            color = col.copy(alpha = 0.7f),
                            start = Offset(cx - tick, cy),
                            end = Offset(cx - targetR * 0.55f, cy),
                            strokeWidth = 1.6f
                        )
                        drawLine(
                            color = col.copy(alpha = 0.7f),
                            start = Offset(cx + targetR * 0.55f, cy),
                            end = Offset(cx + tick, cy),
                            strokeWidth = 1.6f
                        )
                        drawLine(
                            color = col.copy(alpha = 0.7f),
                            start = Offset(cx, cy - tick),
                            end = Offset(cx, cy - targetR * 0.55f),
                            strokeWidth = 1.6f
                        )
                        drawLine(
                            color = col.copy(alpha = 0.7f),
                            start = Offset(cx, cy + targetR * 0.55f),
                            end = Offset(cx, cy + tick),
                            strokeWidth = 1.6f
                        )
                    }

                    // Eye center subtle vertical tick marks
                    drawLine(
                        color = col.copy(alpha = 0.25f),
                        start = Offset(cx, topY + targetR + 12f),
                        end = Offset(cx, topY + targetR + 28f),
                        strokeWidth = 1.2f
                    )
                    drawLine(
                        color = col.copy(alpha = 0.25f),
                        start = Offset(cx, botY - targetR - 28f),
                        end = Offset(cx, botY - targetR - 12f),
                        strokeWidth = 1.2f
                    )
                }
            } else {
                // Mono / Anaglyph center optical crosshair
                val cx = w * 0.5f
                val cy = h * 0.5f
                drawCircle(
                    color = OpticalCyan.copy(alpha = 0.45f),
                    radius = 16.dp.toPx(),
                    center = Offset(cx, cy),
                    style = Stroke(width = 1.5f)
                )
                drawLine(
                    color = OpticalCyan.copy(alpha = 0.35f),
                    start = Offset(cx - 28.dp.toPx(), cy),
                    end = Offset(cx + 28.dp.toPx(), cy),
                    strokeWidth = 1.2f
                )
                drawLine(
                    color = OpticalCyan.copy(alpha = 0.35f),
                    start = Offset(cx, cy - 28.dp.toPx()),
                    end = Offset(cx, cy + 28.dp.toPx()),
                    strokeWidth = 1.2f
                )
            }
        }

        if (showInstructions && isStereoSplit) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 10.dp, start = 12.dp, end = 12.dp)
                    .background(
                        color = SurfaceBase.copy(alpha = 0.78f),
                        shape = RoundedCornerShape(999.dp)
                    )
                    .border(1.dp, OutlineSubtle.copy(alpha = 0.8f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val focusText = if (calibration.viewingMode == ViewingMode.PARALLEL) {
                    stringResource(R.string.guide_instruction_focus)
                } else {
                    "Cross eyes gently to merge dots"
                }
                Text(
                    text = "${stringResource(R.string.guide_instruction_level)}  ·  $focusText  ·  ${stringResource(R.string.guide_instruction_overlap)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
        }
    }
}
