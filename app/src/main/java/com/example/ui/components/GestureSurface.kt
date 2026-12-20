package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.WarmAmber
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout

/**
 * Interactive video player gesture layer supporting:
 * - Single tap: toggle auto-hiding HUD controls
 * - Double tap left side: rewind -10s with animated arc ripple feedback
 * - Double tap right side: fast-forward +10s with animated arc ripple feedback
 * - Press & hold anywhere on screen: instant 2x fast-forward boost until released!
 */
@Composable
fun GestureSurface(
    isLocked: Boolean,
    isBoosted2x: Boolean,
    onSingleTap: () -> Unit,
    onDoubleTapRewind: () -> Unit,
    onDoubleTapForward: () -> Unit,
    onHold2xChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    var surfaceWidthPx by remember { mutableIntStateOf(1) }

    var showLeftSeek by remember { mutableStateOf(false) }
    var showRightSeek by remember { mutableStateOf(false) }
    var leftSeekAccum by remember { mutableIntStateOf(0) }
    var rightSeekAccum by remember { mutableIntStateOf(0) }

    LaunchedEffect(showLeftSeek, leftSeekAccum) {
        if (showLeftSeek) {
            delay(650L)
            showLeftSeek = false
            leftSeekAccum = 0
        }
    }
    LaunchedEffect(showRightSeek, rightSeekAccum) {
        if (showRightSeek) {
            delay(650L)
            showRightSeek = false
            rightSeekAccum = 0
        }
    }

    var lastTapTimeMs by remember { mutableStateOf(0L) }
    var lastTapWasLeft by remember { mutableStateOf(false) }
    var pendingSingleTap by remember { mutableStateOf(false) }

    LaunchedEffect(pendingSingleTap) {
        if (pendingSingleTap) {
            delay(260L)
            if (pendingSingleTap) {
                pendingSingleTap = false
                onSingleTap()
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { surfaceWidthPx = it.width.coerceAtLeast(1) }
            .pointerInput(isLocked) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val tapX = down.position.x
                    val isLeft = tapX < surfaceWidthPx * 0.5f

                    var didHold2x = false
                    val up = try {
                        withTimeout(320L) {
                            waitForUpOrCancellation()
                        }
                    } catch (_: TimeoutCancellationException) {
                        // User is pressing and holding on screen -> trigger 2x speed!
                        if (!isLocked) {
                            didHold2x = true
                            pendingSingleTap = false
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onHold2xChanged(true)
                        }
                        waitForUpOrCancellation()
                    }

                    if (didHold2x) {
                        onHold2xChanged(false)
                        return@awaitEachGesture
                    }

                    if (up != null) {
                        if (isLocked) {
                            onSingleTap()
                            return@awaitEachGesture
                        }

                        val now = System.currentTimeMillis()
                        if (now - lastTapTimeMs < 290L && lastTapWasLeft == isLeft) {
                            // Double tap detected!
                            pendingSingleTap = false
                            lastTapTimeMs = 0L
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (isLeft) {
                                leftSeekAccum += 10
                                showLeftSeek = true
                                showRightSeek = false
                                onDoubleTapRewind()
                            } else {
                                rightSeekAccum += 10
                                showRightSeek = true
                                showLeftSeek = false
                                onDoubleTapForward()
                            }
                        } else {
                            lastTapTimeMs = now
                            lastTapWasLeft = isLeft
                            pendingSingleTap = true
                        }
                    }
                }
            }
    ) {
        // Left double-tap rewind indicator
        AnimatedVisibility(
            visible = showLeftSeek,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(240)),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxWidth(0.45f)
                .fillMaxHeight()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(OpticalCyan.copy(alpha = 0.24f), Color.Transparent)
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Rounded.FastRewind,
                        contentDescription = null,
                        tint = OpticalCyan,
                        modifier = Modifier.size(38.dp)
                    )
                    Text(
                        text = "-${leftSeekAccum}s",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                }
            }
        }

        // Right double-tap fast-forward indicator
        AnimatedVisibility(
            visible = showRightSeek,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(240)),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxWidth(0.45f)
                .fillMaxHeight()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(Color.Transparent, OpticalCyan.copy(alpha = 0.24f))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Rounded.FastForward,
                        contentDescription = null,
                        tint = OpticalCyan,
                        modifier = Modifier.size(38.dp)
                    )
                    Text(
                        text = "+${rightSeekAccum}s",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                }
            }
        }

        // Hold-to-2x top pill indicator
        AnimatedVisibility(
            visible = isBoosted2x,
            enter = fadeIn(tween(100)),
            exit = fadeOut(tween(160)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 68.dp)
        ) {
            Row(
                modifier = Modifier
                    .background(SurfaceElevated.copy(alpha = 0.92f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "2× Speed",
                    style = MaterialTheme.typography.titleSmall,
                    color = WarmAmber
                )
                Spacer(Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.Rounded.FastForward,
                    contentDescription = null,
                    tint = WarmAmber,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
