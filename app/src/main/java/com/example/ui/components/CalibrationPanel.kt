package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.CalibrationProfile
import com.example.model.StereoCalibration
import com.example.model.StereoFormat
import com.example.model.SurroundTheme
import com.example.model.ViewingMode
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.OpticalCyanDim
import com.example.ui.theme.OutlineStrong
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.SurfaceHigh
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarmAmber
import java.util.Locale

/**
 * Reusable stereoscopic calibration panel used inside both the Player drawer sheet
 * and the standalone Calibration tab.
 */
@Composable
fun CalibrationPanelContent(
    calibration: StereoCalibration,
    activeFormat: StereoFormat,
    onUpdate: ((StereoCalibration) -> StereoCalibration) -> Unit,
    onApplyProfile: (CalibrationProfile) -> Unit,
    onReset: () -> Unit,
    onSwapEyes: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header row with Quick Swap & Reset
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "Optical Calibration",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
                Text(
                    text = "Profile: ${calibration.profile.label}  ·  Saved automatically",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = onSwapEyes,
                    modifier = Modifier.testTag("swap_eyes_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SwapHoriz,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Swap")
                }
                TextButton(
                    onClick = onReset,
                    modifier = Modifier.testTag("reset_calibration_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RestartAlt,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = WarmAmber
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Reset", color = WarmAmber)
                }
            }
        }

        // Viewing Mode selector
        SectionLabel("Viewing Mode")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ViewingMode.entries.forEach { mode ->
                val selected = calibration.viewingMode == mode
                SelectablePill(
                    label = mode.label,
                    selected = selected,
                    onClick = { onUpdate { it.copy(viewingMode = mode) } },
                    testTag = "mode_${mode.name.lowercase()}"
                )
            }
        }

        // Preset profiles
        SectionLabel("Preset Profiles")
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                CalibrationProfile.RELAXED,
                CalibrationProfile.CINEMA,
                CalibrationProfile.CALIBRATION
            ).forEach { profile ->
                val selected = calibration.profile == profile
                SelectablePill(
                    label = profile.label,
                    selected = selected,
                    onClick = { onApplyProfile(profile) },
                    modifier = Modifier.weight(1f),
                    testTag = "profile_${profile.name.lowercase()}"
                )
            }
        }

        HorizontalDivider(color = OutlineSubtle)

        // Optical sliders with JetBrains Mono readouts
        CalibrationSliderRow(
            label = "Horizontal Parallax",
            valueText = String.format(Locale.US, "%+.3f", calibration.parallax),
            value = calibration.parallax,
            valueRange = -0.08f..0.08f,
            onValueChange = { v -> onUpdate { it.copy(parallax = v, profile = CalibrationProfile.CUSTOM) } }
        )

        CalibrationSliderRow(
            label = "Eye Gap / Padding",
            valueText = String.format(Locale.US, "%.1f%%", calibration.eyeGap * 100f),
            value = calibration.eyeGap,
            valueRange = 0.0f..0.12f,
            onValueChange = { v -> onUpdate { it.copy(eyeGap = v, profile = CalibrationProfile.CUSTOM) } }
        )

        CalibrationSliderRow(
            label = "Eye Scale / Width",
            valueText = String.format(Locale.US, "%.0f%%", calibration.eyeScale * 100f),
            value = calibration.eyeScale,
            valueRange = 0.72f..1.25f,
            onValueChange = { v -> onUpdate { it.copy(eyeScale = v, profile = CalibrationProfile.CUSTOM) } }
        )

        CalibrationSliderRow(
            label = "Vertical Alignment",
            valueText = String.format(Locale.US, "%+.3f", calibration.verticalOffset),
            value = calibration.verticalOffset,
            valueRange = -0.05f..0.05f,
            onValueChange = { v -> onUpdate { it.copy(verticalOffset = v, profile = CalibrationProfile.CUSTOM) } }
        )

        CalibrationSliderRow(
            label = "Camera Roll Tilt",
            valueText = String.format(Locale.US, "%+.1f°", calibration.rollDeg),
            value = calibration.rollDeg,
            valueRange = -5.0f..5.0f,
            onValueChange = { v -> onUpdate { it.copy(rollDeg = v, profile = CalibrationProfile.CUSTOM) } }
        )

        CalibrationSliderRow(
            label = "Stereo Window Vignette",
            valueText = String.format(Locale.US, "%.0f%%", calibration.vignette * 100f),
            value = calibration.vignette,
            valueRange = 0.0f..0.60f,
            onValueChange = { v -> onUpdate { it.copy(vignette = v, profile = CalibrationProfile.CUSTOM) } }
        )

        if (activeFormat == StereoFormat.DEPTH_2D) {
            CalibrationSliderRow(
                label = "2D→3D Depth Warp (Beta)",
                valueText = String.format(Locale.US, "%.3f", calibration.depthStrength),
                value = calibration.depthStrength,
                valueRange = 0.0f..0.075f,
                accentAmber = true,
                onValueChange = { v -> onUpdate { it.copy(depthStrength = v, profile = CalibrationProfile.CUSTOM) } }
            )
        }

        HorizontalDivider(color = OutlineSubtle)

        // Low-glare surround theme
        SectionLabel("Surround Theme (Anti-Ghosting)")
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SurroundTheme.entries.forEach { theme ->
                val selected = calibration.surroundTheme == theme
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) OpticalCyanDim else SurfaceHigh)
                        .border(
                            width = 1.dp,
                            color = if (selected) OpticalCyan else OutlineSubtle,
                            shape = RoundedCornerShape(12.dp)
                        )
                        .clickable { onUpdate { it.copy(surroundTheme = theme) } }
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(theme.color)
                            .border(1.dp, OutlineStrong, CircleShape)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = theme.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) TextPrimary else TextSecondary,
                        maxLines = 1
                    )
                }
            }
        }

        // Toggle rows
        ToggleOptionRow(
            title = "Fusion Calibration Reticles",
            subtitle = "Top & bottom markers for easy 3-panel lock",
            checked = calibration.showGuides,
            onCheckedChange = { c -> onUpdate { it.copy(showGuides = c) } }
        )

        ToggleOptionRow(
            title = "Aspect Ratio Lock",
            subtitle = "Prevent stretching per-eye video panels",
            checked = calibration.aspectLock,
            onCheckedChange = { c -> onUpdate { it.copy(aspectLock = c) } }
        )

        ToggleOptionRow(
            title = "Sync & GL Telemetry Badge",
            subtitle = "Show renderer backend, FPS & dual-stream drift",
            checked = calibration.showStats,
            onCheckedChange = { c -> onUpdate { it.copy(showStats = c) } }
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = TextMuted
    )
}

@Composable
private fun SelectablePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = ""
) {
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) OpticalCyanDim else SurfaceHigh)
            .border(
                width = 1.dp,
                color = if (selected) OpticalCyan else OutlineSubtle,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) OpticalCyan else TextSecondary,
            maxLines = 1
        )
    }
}

@Composable
private fun CalibrationSliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    accentAmber: Boolean = false,
    onValueChange: (Float) -> Unit
) {
    val accent = if (accentAmber) WarmAmber else OpticalCyan
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                color = accent
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = OutlineSubtle
            ),
            modifier = Modifier.height(34.dp)
        )
    }
}

@Composable
private fun ToggleOptionRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = ObsidianVoid,
                checkedTrackColor = OpticalCyan,
                uncheckedTrackColor = SurfaceHigh,
                uncheckedBorderColor = OutlineStrong
            )
        )
    }
}
