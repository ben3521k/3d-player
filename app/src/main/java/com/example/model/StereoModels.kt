package com.example.model

import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import com.example.R

enum class StereoFormat(val label: String, val shortLabel: String, val shaderCode: Int) {
    SBS("Side-by-Side", "SBS", 0),
    OVER_UNDER("Over-Under", "OU", 1),
    DUAL("Dual Stream", "DUAL", 2),
    DEPTH_2D("2D + Depth (Beta)", "2D+D", 3),
    DEMO_PATTERN("Demo 3D Scene", "DEMO", 4)
}

enum class ViewingMode(val label: String, val shortLabel: String, val shaderCode: Int) {
    PARALLEL("Parallel", "PAR", 0),
    CROSS_EYED("Cross-Eyed", "X-EYE", 1),
    MONO("Mono 2D", "2D", 2),
    ANAGLYPH("Anaglyph", "R/C", 3)
}

enum class SurroundTheme(
    val label: String,
    val color: Color,
    val r: Float,
    val g: Float,
    val b: Float
) {
    OBSIDIAN("Obsidian", Color(0xFF07090D), 0.027f, 0.035f, 0.051f),
    PURE_OLED("Pure OLED", Color(0xFF000000), 0.0f, 0.0f, 0.0f),
    SLATE("Slate", Color(0xFF11161F), 0.067f, 0.086f, 0.122f)
}

enum class CalibrationProfile(val label: String) {
    RELAXED("Relaxed"),
    CINEMA("Cinema"),
    CALIBRATION("Calibration"),
    CUSTOM("Custom")
}

data class StereoCalibration(
    val viewingMode: ViewingMode = ViewingMode.PARALLEL,
    val parallax: Float = 0.0f,          // -0.08 .. +0.08 UV shift
    val verticalOffset: Float = 0.0f,    // -0.05 .. +0.05 UV shift
    val rollDeg: Float = 0.0f,           // -5.0 .. +5.0 degrees
    val eyeScale: Float = 1.0f,          // 0.75 .. 1.30
    val eyeGap: Float = 0.022f,          // 0.00 .. 0.12 fraction of width
    val vignette: Float = 0.18f,         // 0.00 .. 0.60 feathered stereo window mask
    val depthStrength: Float = 0.028f,   // 0.00 .. 0.075 (2D+Depth experimental warp)
    val aspectLock: Boolean = true,
    val surroundTheme: SurroundTheme = SurroundTheme.OBSIDIAN,
    val showGuides: Boolean = true,
    val showStats: Boolean = true,
    val profile: CalibrationProfile = CalibrationProfile.CINEMA
) {
    companion object {
        fun forProfile(profile: CalibrationProfile, current: StereoCalibration): StereoCalibration =
            when (profile) {
                CalibrationProfile.RELAXED -> current.copy(
                    parallax = -0.006f,
                    verticalOffset = 0.0f,
                    rollDeg = 0.0f,
                    eyeScale = 0.94f,
                    eyeGap = 0.042f,
                    vignette = 0.24f,
                    aspectLock = true,
                    profile = CalibrationProfile.RELAXED
                )
                CalibrationProfile.CINEMA -> current.copy(
                    parallax = 0.0f,
                    verticalOffset = 0.0f,
                    rollDeg = 0.0f,
                    eyeScale = 1.0f,
                    eyeGap = 0.018f,
                    vignette = 0.16f,
                    aspectLock = true,
                    profile = CalibrationProfile.CINEMA
                )
                CalibrationProfile.CALIBRATION -> current.copy(
                    parallax = 0.0f,
                    verticalOffset = 0.0f,
                    rollDeg = 0.0f,
                    eyeScale = 0.90f,
                    eyeGap = 0.048f,
                    vignette = 0.08f,
                    showGuides = true,
                    showStats = true,
                    aspectLock = true,
                    profile = CalibrationProfile.CALIBRATION
                )
                CalibrationProfile.CUSTOM -> current.copy(profile = CalibrationProfile.CUSTOM)
            }
    }
}

data class ChapterMarker(
    val id: String,
    val title: String,
    val timeMs: Long
)

data class StereoMediaItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val format: StereoFormat,
    val leftUri: String? = null,
    val rightUri: String? = null,
    val depthUri: String? = null,
    val durationMs: Long = 90_000L,
    @DrawableRes val thumbnailRes: Int? = null,
    val chapters: List<ChapterMarker> = emptyList(),
    val isDemo: Boolean = false,
    val demoSceneId: Int = 0
)

data class SyncMetrics(
    val driftMs: Long = 0L,
    val activeRate: Float = 1.0f,
    val leftTimeMs: Long = 0L,
    val rightTimeMs: Long = 0L,
    val isResyncing: Boolean = false,
    val fps: Int = 60,
    val rendererBackend: String = "GLES 3.0"
)

object DemoCatalog {
    val items: List<StereoMediaItem> = listOf(
        StereoMediaItem(
            id = "demo_tunnel",
            title = "Optical Ring Tunnel",
            subtitle = "Procedural 3D corridor with near/far parallax spheres",
            format = StereoFormat.DEMO_PATTERN,
            durationMs = 90_000L,
            thumbnailRes = R.drawable.img_demo_orb,
            isDemo = true,
            demoSceneId = 0,
            chapters = listOf(
                ChapterMarker("c1", "Entry Aperture", 0L),
                ChapterMarker("c2", "Near-Plane Float", 18_000L),
                ChapterMarker("c3", "Orbital Convergence", 40_000L),
                ChapterMarker("c4", "Deep Infinity", 66_000L)
            )
        ),
        StereoMediaItem(
            id = "demo_horizon",
            title = "Twilight Depth Planes",
            subtitle = "Layered amber & indigo canyon ridges for relaxed viewing",
            format = StereoFormat.DEMO_PATTERN,
            durationMs = 90_000L,
            thumbnailRes = R.drawable.img_demo_canyon,
            isDemo = true,
            demoSceneId = 1,
            chapters = listOf(
                ChapterMarker("h1", "Foreground Ridge", 0L),
                ChapterMarker("h2", "Mid-Plane Drift", 24_000L),
                ChapterMarker("h3", "Golden Crest", 50_000L),
                ChapterMarker("h4", "Atmospheric Fade", 72_000L)
            )
        ),
        StereoMediaItem(
            id = "demo_grid",
            title = "Fusion Calibration Lab",
            subtitle = "5-plane stereo disparity discs & vertical alignment bars",
            format = StereoFormat.DEMO_PATTERN,
            durationMs = 60_000L,
            thumbnailRes = R.drawable.img_demo_depth,
            isDemo = true,
            demoSceneId = 2,
            chapters = listOf(
                ChapterMarker("g1", "Zero Plane Lock", 0L),
                ChapterMarker("g2", "Positive Parallax", 15_000L),
                ChapterMarker("g3", "Negative Pop-Out", 32_000L),
                ChapterMarker("g4", "Edge Mask Check", 46_000L)
            )
        )
    )
}

enum class AppTab(val label: String) {
    HOME("Home"),
    SOURCES("Sources"),
    CALIBRATE("Calibrate")
}

fun formatTimecode(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) / 1000L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0) {
        String.format("%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format("%02d:%02d", minutes, seconds)
    }
}
