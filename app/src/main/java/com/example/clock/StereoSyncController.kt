package com.example.clock

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.view.Surface
import com.example.model.StereoFormat
import com.example.model.StereoMediaItem
import com.example.model.SyncMetrics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Master Clock Synchronization Controller for single and dual-stream stereo playback.
 *
 * - Drives playback from a single master clock (Left MediaPlayer for real video, or
 *   high-precision monotonic wall clock for procedural 3D demo scenes).
 * - For dual streams (DUAL or DEPTH_2D), continuously compares |left.currentPosition - right.currentPosition|:
 *   - Drift 8..40ms  -> applies gentle playbackRate nudging (±2%..±6%) to converge smoothly.
 *   - Drift > 40ms    -> performs a hard seekTo resync (SEEK_CLOSEST on API 26+) and flags isResyncing.
 * - Supports instant hold-for-2x fast-forward boost without losing the user's selected speed.
 */
class StereoSyncController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onVideoAspectChanged: (Float) -> Unit,
    private val onDurationChanged: (Long) -> Unit,
    private val onError: (String) -> Unit
) {
    private var leftPlayer: MediaPlayer? = null
    private var rightPlayer: MediaPlayer? = null

    private var leftSurface: Surface? = null
    private var rightSurface: Surface? = null

    private var currentItem: StereoMediaItem? = null
    private var leftPrepared = false
    private var rightPrepared = false

    private var syncJob: Job? = null
    private var isPlayingState = true
    private var userPlaybackRate = 1.0f
    private var isBoosted2x = false
    private var isLoopingState = true
    private var isMutedState = false
    private var volumeState = 0.85f

    // Internal monotonic clock for procedural demo scenes
    private var demoPositionMs = 0L
    private var demoLastTickMs = SystemClock.elapsedRealtime()
    private var demoDurationMs = 90_000L

    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private val _isPlaying = MutableStateFlow(true)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _syncMetrics = MutableStateFlow(SyncMetrics())
    val syncMetrics: StateFlow<SyncMetrics> = _syncMetrics.asStateFlow()

    private val _isBuffering = MutableStateFlow(false)
    val isBuffering: StateFlow<Boolean> = _isBuffering.asStateFlow()

    val effectiveRate: Float
        get() = if (isBoosted2x) 2.0f else userPlaybackRate

    fun attachSurfaces(left: Surface, right: Surface) {
        leftSurface = left
        rightSurface = right
        runCatching { leftPlayer?.setSurface(left) }
        runCatching { rightPlayer?.setSurface(right) }
        // If a media item was requested before GL surface completed, load it now.
        currentItem?.let { item ->
            if (!item.isDemo && leftPlayer == null) {
                prepareVideoPlayers(item)
            }
        }
    }

    fun load(item: StereoMediaItem) {
        releasePlayers()
        currentItem = item
        _isBuffering.value = !item.isDemo

        if (item.isDemo) {
            demoPositionMs = 0L
            demoDurationMs = item.durationMs.coerceAtLeast(10_000L)
            demoLastTickMs = SystemClock.elapsedRealtime()
            _positionMs.value = 0L
            onDurationChanged(demoDurationMs)
            onVideoAspectChanged(4f / 3f)
            isPlayingState = true
            _isPlaying.value = true
            _isBuffering.value = false
            _syncMetrics.value = _syncMetrics.value.copy(
                driftMs = 0L,
                activeRate = effectiveRate,
                isResyncing = false
            )
            startSyncLoop()
        } else {
            onDurationChanged(item.durationMs)
            prepareVideoPlayers(item)
            startSyncLoop()
        }
    }

    private fun prepareVideoPlayers(item: StereoMediaItem) {
        val leftUriStr = item.leftUri ?: return
        val needsSecondary = item.format == StereoFormat.DUAL || item.format == StereoFormat.DEPTH_2D
        val rightUriStr = if (needsSecondary) (item.rightUri ?: item.depthUri ?: item.leftUri) else null

        leftPrepared = false
        rightPrepared = false

        try {
            val lp = createConfiguredPlayer(
                uriStr = leftUriStr,
                surface = leftSurface,
                isAudioOwner = true,
                onPrepared = { mp ->
                    leftPrepared = true
                    val dur = mp.duration.toLong().coerceAtLeast(0L)
                    if (dur > 0L) onDurationChanged(dur)
                    if (mp.videoWidth > 0 && mp.videoHeight > 0) {
                        onVideoAspectChanged(mp.videoWidth.toFloat() / mp.videoHeight.toFloat())
                    }
                    applyVolumeAndRate(mp, effectiveRate, isAudioOwner = true)
                    mp.isLooping = isLoopingState
                    tryStartPreparedPlayers(needsSecondary)
                },
                onErrorMsg = { msg ->
                    _isBuffering.value = false
                    onError("Left/Master stream error: $msg")
                }
            )
            leftPlayer = lp

            if (needsSecondary && rightUriStr != null) {
                val rp = createConfiguredPlayer(
                    uriStr = rightUriStr,
                    surface = rightSurface,
                    isAudioOwner = false,
                    onPrepared = { mp ->
                        rightPrepared = true
                        applyVolumeAndRate(mp, effectiveRate, isAudioOwner = false)
                        mp.isLooping = isLoopingState
                        tryStartPreparedPlayers(true)
                    },
                    onErrorMsg = { msg ->
                        _isBuffering.value = false
                        onError("Secondary stream error: $msg")
                    }
                )
                rightPlayer = rp
            }
        } catch (e: Exception) {
            _isBuffering.value = false
            onError("Failed to open video source: ${e.message ?: "unsupported format"}")
        }
    }

    private fun createConfiguredPlayer(
        uriStr: String,
        surface: Surface?,
        isAudioOwner: Boolean,
        onPrepared: (MediaPlayer) -> Unit,
        onErrorMsg: (String) -> Unit
    ): MediaPlayer {
        val mp = MediaPlayer()
        mp.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                .build()
        )
        surface?.let { mp.setSurface(it) }
        val uri = Uri.parse(uriStr)
        if (uri.scheme == "http" || uri.scheme == "https") {
            mp.setDataSource(uriStr)
        } else {
            mp.setDataSource(context, uri)
        }
        mp.setOnPreparedListener(onPrepared)
        mp.setOnInfoListener { _, what, _ ->
            if (isAudioOwner) {
                when (what) {
                    MediaPlayer.MEDIA_INFO_BUFFERING_START -> _isBuffering.value = true
                    MediaPlayer.MEDIA_INFO_BUFFERING_END,
                    MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START -> _isBuffering.value = false
                }
            }
            false
        }
        mp.setOnCompletionListener {
            if (isAudioOwner && !isLoopingState) {
                isPlayingState = false
                _isPlaying.value = false
            }
        }
        mp.setOnErrorListener { _, what, extra ->
            Log.e("StereoSync", "MediaPlayer error what=$what extra=$extra")
            onErrorMsg("Codec or URL error ($what/$extra)")
            true
        }
        mp.prepareAsync()
        return mp
    }

    private fun tryStartPreparedPlayers(needsSecondary: Boolean) {
        val allReady = leftPrepared && (!needsSecondary || rightPrepared)
        if (!allReady) return
        _isBuffering.value = false
        if (isPlayingState) {
            runCatching { leftPlayer?.start() }
            runCatching { rightPlayer?.start() }
        }
        _isPlaying.value = isPlayingState
    }

    private fun applyVolumeAndRate(mp: MediaPlayer, rate: Float, isAudioOwner: Boolean) {
        val vol = if (isAudioOwner && !isMutedState) volumeState.coerceIn(0f, 1f) else 0f
        runCatching { mp.setVolume(vol, vol) }
        runCatching {
            val safeRate = rate.coerceIn(0.25f, 3.0f)
            val params = PlaybackParams().setSpeed(safeRate).setPitch(1.0f)
            mp.playbackParams = params
            if (!isPlayingState && mp.isPlaying) {
                mp.pause()
            }
        }
    }

    fun play() {
        isPlayingState = true
        _isPlaying.value = true
        demoLastTickMs = SystemClock.elapsedRealtime()
        if (leftPrepared) runCatching { leftPlayer?.start() }
        if (rightPrepared) runCatching { rightPlayer?.start() }
    }

    fun pause() {
        isPlayingState = false
        _isPlaying.value = false
        if (leftPrepared) runCatching { leftPlayer?.pause() }
        if (rightPrepared) runCatching { rightPlayer?.pause() }
    }

    fun togglePlay() {
        if (isPlayingState) pause() else play()
    }

    fun seekTo(targetMs: Long) {
        val clamped = targetMs.coerceAtLeast(0L)
        if (currentItem?.isDemo == true) {
            demoPositionMs = clamped.coerceIn(0L, demoDurationMs)
            _positionMs.value = demoPositionMs
            demoLastTickMs = SystemClock.elapsedRealtime()
            return
        }
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            MediaPlayer.SEEK_CLOSEST
        } else {
            @Suppress("DEPRECATION")
            0
        }
        if (leftPrepared) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    leftPlayer?.seekTo(clamped, mode)
                } else {
                    leftPlayer?.seekTo(clamped.toInt())
                }
            }
        }
        if (rightPrepared) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    rightPlayer?.seekTo(clamped, mode)
                } else {
                    rightPlayer?.seekTo(clamped.toInt())
                }
            }
        }
        _positionMs.value = clamped
    }

    fun setPlaybackRate(rate: Float) {
        userPlaybackRate = rate.coerceIn(0.5f, 2.0f)
        applyActiveRate()
    }

    fun setHoldBoost2x(active: Boolean) {
        if (isBoosted2x == active) return
        isBoosted2x = active
        applyActiveRate()
    }

    private fun applyActiveRate() {
        val r = effectiveRate
        _syncMetrics.value = _syncMetrics.value.copy(activeRate = r)
        if (leftPrepared) leftPlayer?.let { applyVolumeAndRate(it, r, isAudioOwner = true) }
        if (rightPrepared) rightPlayer?.let { applyVolumeAndRate(it, r, isAudioOwner = false) }
    }

    fun setMuted(muted: Boolean) {
        isMutedState = muted
        val vol = if (muted) 0f else volumeState
        leftPlayer?.let { runCatching { it.setVolume(vol, vol) } }
    }

    fun setVolume(volume: Float) {
        volumeState = volume.coerceIn(0f, 1f)
        if (!isMutedState) {
            leftPlayer?.let { runCatching { it.setVolume(volumeState, volumeState) } }
        }
    }

    fun setLooping(loop: Boolean) {
        isLoopingState = loop
        leftPlayer?.isLooping = loop
        rightPlayer?.isLooping = loop
    }

    fun updateRendererTelemetry(fps: Int, backend: String) {
        _syncMetrics.value = _syncMetrics.value.copy(fps = fps, rendererBackend = backend)
    }

    private fun startSyncLoop() {
        syncJob?.cancel()
        syncJob = scope.launch {
            while (isActive) {
                val item = currentItem
                if (item == null) {
                    delay(100L)
                    continue
                }

                if (item.isDemo) {
                    val now = SystemClock.elapsedRealtime()
                    val dt = (now - demoLastTickMs).coerceIn(0L, 250L)
                    demoLastTickMs = now
                    if (isPlayingState) {
                        demoPositionMs += (dt * effectiveRate).toLong()
                        if (demoPositionMs >= demoDurationMs) {
                            demoPositionMs = if (isLoopingState) {
                                demoPositionMs % demoDurationMs
                            } else {
                                isPlayingState = false
                                _isPlaying.value = false
                                demoDurationMs
                            }
                        }
                    }
                    _positionMs.value = demoPositionMs
                    _syncMetrics.value = _syncMetrics.value.copy(
                        driftMs = 0L,
                        activeRate = effectiveRate,
                        leftTimeMs = demoPositionMs,
                        rightTimeMs = demoPositionMs,
                        isResyncing = false
                    )
                    delay(50L)
                } else {
                    val lp = leftPlayer
                    val rp = rightPlayer
                    val lTime = if (leftPrepared && lp != null) {
                        runCatching { lp.currentPosition.toLong() }.getOrDefault(0L)
                    } else 0L
                    _positionMs.value = lTime

                    if (rightPrepared && rp != null && isPlayingState) {
                        val rTime = runCatching { rp.currentPosition.toLong() }.getOrDefault(0L)
                        val diff = lTime - rTime // >0 means right is behind left
                        val absDiff = abs(diff)
                        var resyncing = false
                        val baseRate = effectiveRate

                        if (absDiff > HARD_RESYNC_THRESHOLD_MS) {
                            // Hard seek resync when drift exceeds ~40ms
                            resyncing = true
                            runCatching {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    rp.seekTo(lTime, MediaPlayer.SEEK_CLOSEST)
                                } else {
                                    rp.seekTo(lTime.toInt())
                                }
                            }
                            applyVolumeAndRate(rp, baseRate, isAudioOwner = false)
                        } else if (absDiff > SOFT_NUDGE_THRESHOLD_MS) {
                            // Soft playbackRate nudging for small drift
                            val nudge = (diff.toFloat() / 600f).coerceIn(-0.06f, 0.06f)
                            applyVolumeAndRate(rp, (baseRate + nudge).coerceIn(0.4f, 2.5f), isAudioOwner = false)
                        } else {
                            applyVolumeAndRate(rp, baseRate, isAudioOwner = false)
                        }

                        _syncMetrics.value = _syncMetrics.value.copy(
                            driftMs = absDiff,
                            activeRate = baseRate,
                            leftTimeMs = lTime,
                            rightTimeMs = rTime,
                            isResyncing = resyncing
                        )
                    } else {
                        _syncMetrics.value = _syncMetrics.value.copy(
                            driftMs = 0L,
                            activeRate = effectiveRate,
                            leftTimeMs = lTime,
                            rightTimeMs = lTime,
                            isResyncing = false
                        )
                    }
                    delay(60L)
                }
            }
        }
    }

    private fun releasePlayers() {
        syncJob?.cancel()
        syncJob = null
        leftPrepared = false
        rightPrepared = false
        runCatching { leftPlayer?.stop() }
        runCatching { leftPlayer?.reset() }
        runCatching { leftPlayer?.release() }
        runCatching { rightPlayer?.stop() }
        runCatching { rightPlayer?.reset() }
        runCatching { rightPlayer?.release() }
        leftPlayer = null
        rightPlayer = null
    }

    fun release() {
        releasePlayers()
        leftSurface = null
        rightSurface = null
    }

    companion object {
        private const val SOFT_NUDGE_THRESHOLD_MS = 8L
        private const val HARD_RESYNC_THRESHOLD_MS = 40L
    }
}
