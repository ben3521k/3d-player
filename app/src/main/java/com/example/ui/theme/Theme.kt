package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val StereoDarkColorScheme = darkColorScheme(
    primary = OpticalCyan,
    onPrimary = ObsidianVoid,
    primaryContainer = OpticalCyanDim,
    onPrimaryContainer = OpticalCyanGlow,
    secondary = WarmAmber,
    onSecondary = ObsidianVoid,
    secondaryContainer = WarmAmberDim,
    onSecondaryContainer = WarmAmber,
    tertiary = OpticIndigo,
    onTertiary = ObsidianVoid,
    background = ObsidianVoid,
    onBackground = TextPrimary,
    surface = SurfaceBase,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = PureOledBlack,
    surfaceContainerLow = SurfaceBase,
    surfaceContainer = SurfaceElevated,
    surfaceContainerHigh = SurfaceHigh,
    surfaceContainerHighest = OutlineSubtle,
    outline = OutlineStrong,
    outlineVariant = OutlineSubtle,
    error = OpticCoral,
    onError = ObsidianVoid,
)

private val StereoShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun StereoViewTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = StereoDarkColorScheme,
        typography = StereoTypography,
        shapes = StereoShapes,
        content = content
    )
}
