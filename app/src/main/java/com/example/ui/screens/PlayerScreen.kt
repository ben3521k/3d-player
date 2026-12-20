package com.example.ui.screens

import android.view.Surface
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.CalibrationProfile
import com.example.model.StereoCalibration
import com.example.model.StereoFormat
import com.example.model.ViewingMode
import com.example.model.formatTimecode
import com.example.ui.components.CalibrationPanelContent
import com.example.ui.components.FusionOverlay
import com.example.ui.components.GestureSurface
import com.example.ui.components.SegmentedProgressBar
import com.example.ui.components.StereoSurfaceView
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.OpticCoral
import com.example.ui.theme.OpticEmerald
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.OpticalCyanDim
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceHigh
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarmAmber
import com.example.viewmodel.StereoUiState
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    state: StereoUiState,
    inPipMode: Boolean,
    onBack: () -> Unit,
    onSurfacesReady: (Surface, Surface) -> Unit,
    onFpsUpdated: (Int, String) -> Unit,
    onTogglePlay: () -> Unit,
    onSeekBy: (Long) -> Unit,
    onSeekFraction: (Float) -> Unit,
    onSetSpeed: (Float) -> Unit,
    onSetHoldBoost2x: (Boolean) -> Unit,
    onToggleMute: () -> Unit,
    onSetVolume: (Float) -> Unit,
    onToggleLoop: () -> Unit,
    onAddChapter: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onEnterPip: () -> Unit,
    onToggleLock: () -> Unit,
    onSwapEyes: () -> Unit,
    onToggleGuides: () -> Unit,
    onSetViewingMode: (ViewingMode) -> Unit,
    onOpenCalibrationSheet: (Boolean) -> Unit,
    onUpdateCalibration: ((StereoCalibration) -> StereoCalibration) -> Unit,
    onApplyProfile: (CalibrationProfile) -> Unit,
    onResetCalibration: () -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier
) {
    var controlsVisible by remember { mutableStateOf(true) }
    var lastInteractionMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var speedMenuExpanded by remember { mutableStateOf(false) }
    var showVolumeSlider by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }

    val activeRate = if (state.isBoosted2x) 2.0f else state.playbackSpeed

    BackHandler {
        when {
            state.isCalibrationSheetOpen -> onOpenCalibrationSheet(false)
            state.isFullscreen -> onToggleFullscreen()
            else -> onBack()
        }
    }

    // Auto-hide transport HUD after 4s while playing and unobstructed
    LaunchedEffect(
        controlsVisible,
        lastInteractionMs,
        state.isPlaying,
        state.isCalibrationSheetOpen,
        speedMenuExpanded,
        showVolumeSlider
    ) {
        if (controlsVisible && state.isPlaying && !state.isCalibrationSheetOpen && !speedMenuExpanded && !showVolumeSlider) {
            delay(4000L)
            controlsVisible = false
        }
    }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    fun bumpInteraction() {
        lastInteractionMs = System.currentTimeMillis()
        controlsVisible = true
    }

    val currentChapter = remember(state.positionMs, state.currentMedia.chapters) {
        state.currentMedia.chapters.lastOrNull { it.timeMs <= state.positionMs }?.title
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(state.calibration.surroundTheme.color)
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.Spacebar, Key.K -> {
                        onTogglePlay(); bumpInteraction(); true
                    }
                    Key.DirectionLeft -> {
                        onSeekBy(if (event.isShiftPressed) -15_000L else -5_000L); bumpInteraction(); true
                    }
                    Key.DirectionRight -> {
                        onSeekBy(if (event.isShiftPressed) 15_000L else 5_000L); bumpInteraction(); true
                    }
                    Key.M -> {
                        onToggleMute(); bumpInteraction(); true
                    }
                    Key.F -> {
                        onToggleFullscreen(); bumpInteraction(); true
                    }
                    Key.S -> {
                        onSwapEyes(); bumpInteraction(); true
                    }
                    Key.G -> {
                        onToggleGuides(); bumpInteraction(); true
                    }
                    Key.R -> {
                        onResetCalibration(); bumpInteraction(); true
                    }
                    else -> false
                }
            }
    ) {
        // 1. Hardware OpenGL ES / Canvas Fallback Stereoscopic Viewport
        StereoSurfaceView(
            calibration = state.calibration,
            sourceFormat = state.currentMedia.format,
            demoSceneId = state.currentMedia.demoSceneId,
            videoAspect = state.videoAspect,
            isPlaying = state.isPlaying,
            playbackRate = activeRate,
            isOpenGlSupported = state.isOpenGlSupported,
            onSurfacesReady = onSurfacesReady,
            onFpsUpdated = onFpsUpdated,
            modifier = Modifier.fillMaxSize()
        )

        // 2. Toggleable Free-View Calibration Overlay (hidden during PiP)
        if (state.calibration.showGuides && !inPipMode) {
            FusionOverlay(
                calibration = state.calibration,
                showInstructions = !controlsVisible
            )
        }

        // 3. Touch Gesture Surface (Single Tap HUD, Double Tap ±10s, Hold = 2× Speed!)
        if (!inPipMode) {
            GestureSurface(
                isLocked = state.isControlsLocked,
                isBoosted2x = state.isBoosted2x,
                onSingleTap = {
                    if (controlsVisible) {
                        controlsVisible = false
                        showVolumeSlider = false
                    } else {
                        bumpInteraction()
                    }
                },
                onDoubleTapRewind = { onSeekBy(-10_000L) },
                onDoubleTapForward = { onSeekBy(10_000L) },
                onHold2xChanged = onSetHoldBoost2x
            )
        }

        // 4. Buffering Indicator
        if (state.isBuffering && !inPipMode) {
            CircularProgressIndicator(
                color = OpticalCyan,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        // 5. Locked-State Minimal Unlock Pill
        if (!inPipMode && state.isControlsLocked && controlsVisible) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(16.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(SurfaceElevated.copy(alpha = 0.9f))
                    .border(1.dp, WarmAmber.copy(alpha = 0.7f), RoundedCornerShape(999.dp))
                    .clickable {
                        onToggleLock()
                        bumpInteraction()
                    }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Rounded.Lock, contentDescription = "Unlock controls", tint = WarmAmber, modifier = Modifier.size(18.dp))
                Text("Unlock", style = MaterialTheme.typography.labelLarge, color = WarmAmber)
            }
        }

        // 6. Auto-hiding Full Transport HUD
        if (!inPipMode && !state.isControlsLocked) {
            // Top Gradient Bar
            AnimatedVisibility(
                visible = controlsVisible,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(240)),
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(ObsidianVoid.copy(alpha = 0.88f), Color.Transparent)
                            )
                        )
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier.testTag("player_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = stringResource(R.string.cd_back),
                                    tint = TextPrimary
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = state.currentMedia.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "${state.currentMedia.format.shortLabel} · ${state.calibration.viewingMode.shortLabel}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = OpticalCyan
                                    )
                                    if (state.calibration.showStats) {
                                        val isDual = state.currentMedia.format == StereoFormat.DUAL ||
                                            state.currentMedia.format == StereoFormat.DEPTH_2D
                                        val metrics = state.syncMetrics
                                        val syncColor = when {
                                            metrics.isResyncing -> WarmAmber
                                            isDual && metrics.driftMs > 25 -> WarmAmber
                                            else -> OpticEmerald
                                        }
                                        val syncText = if (isDual) {
                                            "Δ ${metrics.driftMs}ms · ${metrics.fps}fps"
                                        } else {
                                            "${metrics.rendererBackend} · ${metrics.fps}fps"
                                        }
                                        Text(
                                            text = syncText,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = syncColor
                                        )
                                    }
                                }
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { onSwapEyes(); bumpInteraction() },
                                modifier = Modifier.testTag("player_swap_eyes_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SwapHoriz,
                                    contentDescription = stringResource(R.string.cd_swap_eyes),
                                    tint = if (state.calibration.viewingMode == ViewingMode.CROSS_EYED) WarmAmber else TextPrimary
                                )
                            }
                            IconButton(
                                onClick = { onToggleGuides(); bumpInteraction() },
                                modifier = Modifier.testTag("player_guides_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CenterFocusStrong,
                                    contentDescription = stringResource(R.string.cd_guides),
                                    tint = if (state.calibration.showGuides) OpticalCyan else TextSecondary
                                )
                            }
                            IconButton(
                                onClick = { onOpenCalibrationSheet(true) },
                                modifier = Modifier.testTag("player_calibrate_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Tune,
                                    contentDescription = stringResource(R.string.cd_calibrate),
                                    tint = TextPrimary
                                )
                            }
                            IconButton(
                                onClick = { onToggleLock() },
                                modifier = Modifier.testTag("player_lock_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LockOpen,
                                    contentDescription = stringResource(R.string.cd_lock),
                                    tint = TextSecondary
                                )
                            }
                        }
                    }
                }
            }

            // Center Playback Buttons
            AnimatedVisibility(
                visible = controlsVisible && !state.isBuffering && !state.isBoosted2x,
                enter = fadeIn(tween(160)),
                exit = fadeOut(tween(220)),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { onSeekBy(-10_000L); bumpInteraction() },
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(ObsidianVoid.copy(alpha = 0.56f))
                            .testTag("player_rewind_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Replay10,
                            contentDescription = stringResource(R.string.cd_rewind),
                            tint = TextPrimary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    IconButton(
                        onClick = { onTogglePlay(); bumpInteraction() },
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(OpticalCyan)
                            .testTag("player_play_pause_button")
                    ) {
                        Icon(
                            imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(if (state.isPlaying) R.string.cd_pause else R.string.cd_play),
                            tint = ObsidianVoid,
                            modifier = Modifier.size(38.dp)
                        )
                    }
                    IconButton(
                        onClick = { onSeekBy(10_000L); bumpInteraction() },
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(ObsidianVoid.copy(alpha = 0.56f))
                            .testTag("player_forward_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Forward10,
                            contentDescription = stringResource(R.string.cd_forward),
                            tint = TextPrimary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }

            // Bottom Transport HUD
            AnimatedVisibility(
                visible = controlsVisible,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(240)),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, ObsidianVoid.copy(alpha = 0.92f))
                            )
                        )
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // Optional expandable volume slider
                    AnimatedVisibility(visible = showVolumeSlider) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                                .background(SurfaceElevated.copy(alpha = 0.9f), RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (state.isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = null,
                                tint = OpticalCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Slider(
                                value = if (state.isMuted) 0f else state.volume,
                                onValueChange = { onSetVolume(it); bumpInteraction() },
                                colors = SliderDefaults.colors(
                                    thumbColor = OpticalCyan,
                                    activeTrackColor = OpticalCyan,
                                    inactiveTrackColor = OutlineSubtle
                                ),
                                modifier = Modifier.weight(1f).height(30.dp)
                            )
                            Text(
                                text = "${(if (state.isMuted) 0 else (state.volume * 100).toInt())}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                    }

                    // Segmented Chapter Scrubber
                    SegmentedProgressBar(
                        positionMs = state.positionMs,
                        durationMs = state.durationMs,
                        chapters = state.currentMedia.chapters,
                        onSeekFraction = { f -> onSeekFraction(f); bumpInteraction() }
                    )

                    // Timecode + Chapter + Gesture hint row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "${formatTimecode(state.positionMs)} / ${formatTimecode(state.durationMs)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextPrimary
                            )
                            if (!currentChapter.isNullOrBlank()) {
                                Text(
                                    text = "·  $currentChapter",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = WarmAmber,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Text(
                            text = "Hold for 2× · 2× tap ±10s",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }

                    // Secondary Options Bar (Scrollable on narrow phones)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Viewing mode cycle chip
                        Box(
                            modifier = Modifier
                                .height(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(OpticalCyanDim.copy(alpha = 0.65f))
                                .border(1.dp, OpticalCyan.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                                .clickable {
                                    val modes = ViewingMode.entries
                                    val next = modes[(modes.indexOf(state.calibration.viewingMode) + 1) % modes.size]
                                    onSetViewingMode(next)
                                    bumpInteraction()
                                }
                                .padding(horizontal = 12.dp)
                                .testTag("player_mode_cycle_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = state.calibration.viewingMode.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = OpticalCyan
                            )
                        }

                        // Speed dropdown chip
                        Box {
                            Row(
                                modifier = Modifier
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(SurfaceHigh.copy(alpha = 0.85f))
                                    .clickable { speedMenuExpanded = true }
                                    .padding(horizontal = 12.dp)
                                    .testTag("player_speed_button"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Rounded.Speed, contentDescription = stringResource(R.string.cd_speed), tint = TextPrimary, modifier = Modifier.size(18.dp))
                                Text(
                                    text = "${activeRate}x",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (state.isBoosted2x) WarmAmber else TextPrimary
                                )
                            }
                            DropdownMenu(
                                expanded = speedMenuExpanded,
                                onDismissRequest = { speedMenuExpanded = false }
                            ) {
                                listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { spd ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = if (spd == 1.0f) "1.0x (Normal)" else "${spd}x",
                                                color = if (spd == state.playbackSpeed) OpticalCyan else TextPrimary
                                            )
                                        },
                                        onClick = {
                                            onSetSpeed(spd)
                                            speedMenuExpanded = false
                                            bumpInteraction()
                                        }
                                    )
                                }
                            }
                        }

                        IconButton(
                            onClick = {
                                showVolumeSlider = !showVolumeSlider
                                bumpInteraction()
                            },
                            modifier = Modifier.testTag("player_volume_button")
                        ) {
                            Icon(
                                imageVector = if (state.isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = stringResource(if (state.isMuted) R.string.cd_unmute else R.string.cd_mute),
                                tint = if (state.isMuted) OpticCoral else TextPrimary
                            )
                        }

                        IconButton(
                            onClick = { onToggleLoop(); bumpInteraction() },
                            modifier = Modifier.testTag("player_loop_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Repeat,
                                contentDescription = "Toggle loop",
                                tint = if (state.isLooping) OpticalCyan else TextSecondary
                            )
                        }

                        IconButton(
                            onClick = { onAddChapter(); bumpInteraction() },
                            modifier = Modifier.testTag("player_add_chapter_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BookmarkAdd,
                                contentDescription = "Add chapter marker",
                                tint = TextPrimary
                            )
                        }

                        IconButton(
                            onClick = onEnterPip,
                            modifier = Modifier.testTag("player_pip_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PictureInPictureAlt,
                                contentDescription = stringResource(R.string.cd_pip),
                                tint = TextPrimary
                            )
                        }

                        IconButton(
                            onClick = { onToggleFullscreen(); bumpInteraction() },
                            modifier = Modifier.testTag("player_fullscreen_button")
                        ) {
                            Icon(
                                imageVector = if (state.isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                                contentDescription = stringResource(R.string.cd_fullscreen),
                                tint = TextPrimary
                            )
                        }
                    }
                }
            }
        }

        // 7. Error Banner if stream/codec fails
        state.errorBanner?.let { msg ->
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(top = 64.dp, start = 16.dp, end = 16.dp)
                    .background(OpticCoral.copy(alpha = 0.92f), RoundedCornerShape(12.dp))
                    .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = ObsidianVoid,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismissError) {
                    Icon(Icons.Rounded.Close, contentDescription = "Dismiss error", tint = ObsidianVoid)
                }
            }
        }

        // 8. Calibration Drawer Modal Sheet
        if (state.isCalibrationSheetOpen) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { onOpenCalibrationSheet(false) },
                sheetState = sheetState,
                containerColor = SurfaceElevated,
                contentColor = TextPrimary
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 28.dp)
                ) {
                    CalibrationPanelContent(
                        calibration = state.calibration,
                        activeFormat = state.currentMedia.format,
                        onUpdate = onUpdateCalibration,
                        onApplyProfile = onApplyProfile,
                        onReset = onResetCalibration,
                        onSwapEyes = onSwapEyes
                    )
                }
            }
        }
    }
}
