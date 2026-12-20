package com.example.ui.screens

import android.view.Surface
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.example.model.CalibrationProfile
import com.example.model.StereoCalibration
import com.example.model.StereoFormat
import com.example.ui.components.CalibrationPanelContent
import com.example.ui.components.FusionOverlay
import com.example.ui.components.StereoSurfaceView
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.StereoUiState

@Composable
fun CalibrateTabScreen(
    state: StereoUiState,
    onSurfacesReady: (Surface, Surface) -> Unit,
    onFpsUpdated: (Int, String) -> Unit,
    onUpdateCalibration: ((StereoCalibration) -> StereoCalibration) -> Unit,
    onApplyProfile: (CalibrationProfile) -> Unit,
    onReset: () -> Unit,
    onSwapEyes: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianVoid),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Stereo Calibration",
                    style = MaterialTheme.typography.headlineLarge,
                    color = TextPrimary
                )
                Text(
                    text = "Tune parallax, inter-eye spacing, and stereo window masking on the live optical preview.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
        }

        // Live Stereoscopic Preview Viewport
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(state.calibration.surroundTheme.color)
                    .border(1.dp, OutlineSubtle, RoundedCornerShape(18.dp))
            ) {
                StereoSurfaceView(
                    calibration = state.calibration,
                    sourceFormat = StereoFormat.DEMO_PATTERN,
                    demoSceneId = 2, // Always show Calibration Lab scene in Calibrate tab
                    videoAspect = 4f / 3f,
                    isPlaying = true,
                    playbackRate = 1.0f,
                    isOpenGlSupported = state.isOpenGlSupported,
                    onSurfacesReady = onSurfacesReady,
                    onFpsUpdated = onFpsUpdated,
                    modifier = Modifier.fillMaxSize()
                )
                if (state.calibration.showGuides) {
                    FusionOverlay(
                        calibration = state.calibration,
                        showInstructions = true
                    )
                }
            }
        }

        // Calibration Controls Card
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SurfaceElevated,
                border = androidx.compose.foundation.BorderStroke(1.dp, OutlineSubtle)
            ) {
                CalibrationPanelContent(
                    calibration = state.calibration,
                    activeFormat = state.currentMedia.format,
                    onUpdate = onUpdateCalibration,
                    onApplyProfile = onApplyProfile,
                    onReset = onReset,
                    onSwapEyes = onSwapEyes,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }

        // Guided Free-Viewing Steps
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SurfaceElevated,
                border = androidx.compose.foundation.BorderStroke(1.dp, OutlineSubtle)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Visibility, contentDescription = null, tint = OpticalCyan)
                        Text(
                            text = "How to Free-View Without Glasses",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }
                    StepText("1", "Hold the device level about forearm distance (35–45 cm) from your eyes.")
                    StepText("2", "Parallel mode: relax your gaze past the screen. Cross-Eyed: gently converge inward.")
                    StepText("3", "You'll briefly see 4 markers—let them drift until the center 2 merge into 3 sharp panels.")
                    StepText("4", "Fine-tune Eye Gap and Vertical Alignment until fusion feels effortless and glare-free.")
                }
            }
        }
    }
}

@Composable
private fun StepText(num: String, body: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = num,
            style = MaterialTheme.typography.labelMedium,
            color = OpticalCyan
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )
    }
}
