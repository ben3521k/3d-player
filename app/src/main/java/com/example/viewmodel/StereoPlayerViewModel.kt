package com.example.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.view.Surface
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.clock.StereoSyncController
import com.example.data.CalibrationStore
import com.example.gl.StereoRenderer
import com.example.model.AppTab
import com.example.model.CalibrationProfile
import com.example.model.ChapterMarker
import com.example.model.DemoCatalog
import com.example.model.StereoCalibration
import com.example.model.StereoFormat
import com.example.model.StereoMediaItem
import com.example.model.SurroundTheme
import com.example.model.SyncMetrics
import com.example.model.ViewingMode
import com.example.model.formatTimecode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class StereoUiState(
    val activeTab: AppTab = AppTab.HOME,
    val isInPlayer: Boolean = false,
    val isFullscreen: Boolean = false,
    val isControlsLocked: Boolean = false,
    val isCalibrationSheetOpen: Boolean = false,
    val currentMedia: StereoMediaItem = DemoCatalog.items.first(),
    val recentMedia: List<StereoMediaItem> = DemoCatalog.items,
    val durationMs: Long = DemoCatalog.items.first().durationMs,
    val positionMs: Long = 0L,
    val isPlaying: Boolean = true,
    val isBuffering: Boolean = false,
    val playbackSpeed: Float = 1.0f,
    val isBoosted2x: Boolean = false,
    val isMuted: Boolean = false,
    val volume: Float = 0.85f,
    val isLooping: Boolean = true,
    val calibration: StereoCalibration = StereoCalibration(),
    val syncMetrics: SyncMetrics = SyncMetrics(),
    val isOpenGlSupported: Boolean = true,
    val videoAspect: Float = 16f / 9f,
    val errorBanner: String? = null,
    val statusToast: String? = null,
    val lastRemoteUrl: String = "",
    // Staged URIs for Dual Stream & 2D+Depth picking
    val pendingLeftUri: String? = null,
    val pendingLeftName: String? = null,
    val pendingRightUri: String? = null,
    val pendingRightName: String? = null
)

/**
 * Central ViewModel acting as the Android equivalent of `useStereoPlayer`.
 * Exposes reactive UI state and imperative control methods:
 * loadSBS, loadOverUnder, loadDual, loadDepth2D, loadDemo, loadRemoteUrl,
 * calibrate, applyProfile, resetCalibration, swapEyes, toggleGuides, etc.
 */
class StereoPlayerViewModel(application: Application) : AndroidViewModel(application) {

    private val store = CalibrationStore(application.applicationContext)
    private val glSupported = StereoRenderer.isOpenGlEsSupported(application.applicationContext)

    private val _uiState = MutableStateFlow(
        StereoUiState(
            isOpenGlSupported = glSupported,
            syncMetrics = SyncMetrics(
                rendererBackend = if (glSupported) "GLES ${StereoRenderer.detectGlEsVersion(application.applicationContext)}.0" else "2D Canvas"
            )
        )
    )
    val uiState: StateFlow<StereoUiState> = _uiState.asStateFlow()

    val syncController = StereoSyncController(
        context = application.applicationContext,
        scope = viewModelScope,
        onVideoAspectChanged = { aspect ->
            _uiState.update { it.copy(videoAspect = aspect) }
        },
        onDurationChanged = { dur ->
            _uiState.update { it.copy(durationMs = dur.coerceAtLeast(1_000L)) }
        },
        onError = { msg ->
            _uiState.update { it.copy(errorBanner = msg) }
        }
    )

    init {
        viewModelScope.launch {
            val savedCal = store.calibrationFlow.first()
            val savedUrl = store.lastRemoteUrlFlow.first()
            _uiState.update { it.copy(calibration = savedCal, lastRemoteUrl = savedUrl) }
        }
        viewModelScope.launch {
            syncController.positionMs.collect { pos ->
                _uiState.update { it.copy(positionMs = pos) }
            }
        }
        viewModelScope.launch {
            syncController.isPlaying.collect { playing ->
                _uiState.update { it.copy(isPlaying = playing) }
            }
        }
        viewModelScope.launch {
            syncController.syncMetrics.collect { metrics ->
                _uiState.update { it.copy(syncMetrics = metrics) }
            }
        }
        viewModelScope.launch {
            syncController.isBuffering.collect { buffering ->
                _uiState.update { it.copy(isBuffering = buffering) }
            }
        }
        // Start with the first demo scene preloaded so Calibrate preview is live immediately
        syncController.load(DemoCatalog.items.first())
    }

    fun selectTab(tab: AppTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun openPlayerWithCurrent() {
        _uiState.update { it.copy(isInPlayer = true, errorBanner = null) }
    }

    fun closePlayer() {
        _uiState.update {
            it.copy(
                isInPlayer = false,
                isFullscreen = false,
                isCalibrationSheetOpen = false,
                isBoosted2x = false
            )
        }
        syncController.setHoldBoost2x(false)
    }

    fun onSurfacesReady(left: Surface, right: Surface) {
        syncController.attachSurfaces(left, right)
    }

    fun onFpsUpdated(fps: Int, backend: String) {
        syncController.updateRendererTelemetry(fps, backend)
    }

    fun loadDemo(item: StereoMediaItem) {
        playItem(item)
    }

    fun loadSBS(uri: Uri, displayName: String = "Local SBS Video") {
        persistReadPermission(uri)
        val item = StereoMediaItem(
            id = "sbs_${UUID.randomUUID().toString().take(8)}",
            title = cleanTitle(displayName),
            subtitle = "Local Side-by-Side stereo source",
            format = StereoFormat.SBS,
            leftUri = uri.toString(),
            durationMs = 0L,
            chapters = listOf(ChapterMarker("start", "Start", 0L))
        )
        playItem(item)
    }

    fun loadOverUnder(uri: Uri, displayName: String = "Local Over-Under Video") {
        persistReadPermission(uri)
        val item = StereoMediaItem(
            id = "ou_${UUID.randomUUID().toString().take(8)}",
            title = cleanTitle(displayName),
            subtitle = "Local Over-Under stereo source",
            format = StereoFormat.OVER_UNDER,
            leftUri = uri.toString(),
            durationMs = 0L,
            chapters = listOf(ChapterMarker("start", "Start", 0L))
        )
        playItem(item)
    }

    fun stageLeftFile(uri: Uri, name: String) {
        persistReadPermission(uri)
        _uiState.update { it.copy(pendingLeftUri = uri.toString(), pendingLeftName = cleanTitle(name)) }
    }

    fun stageRightFile(uri: Uri, name: String) {
        persistReadPermission(uri)
        _uiState.update { it.copy(pendingRightUri = uri.toString(), pendingRightName = cleanTitle(name)) }
    }

    fun clearStagedFiles() {
        _uiState.update {
            it.copy(pendingLeftUri = null, pendingLeftName = null, pendingRightUri = null, pendingRightName = null)
        }
    }

    fun loadDual(leftUri: Uri, rightUri: Uri, title: String = "Dual Stream 3D") {
        persistReadPermission(leftUri)
        persistReadPermission(rightUri)
        val item = StereoMediaItem(
            id = "dual_${UUID.randomUUID().toString().take(8)}",
            title = title,
            subtitle = "Synchronized Dual L/R streams",
            format = StereoFormat.DUAL,
            leftUri = leftUri.toString(),
            rightUri = rightUri.toString(),
            durationMs = 0L,
            chapters = listOf(ChapterMarker("start", "Start", 0L))
        )
        clearStagedFiles()
        playItem(item)
    }

    fun loadDepth2D(videoUri: Uri, depthUri: Uri, title: String = "2D + Depth Video") {
        persistReadPermission(videoUri)
        persistReadPermission(depthUri)
        val item = StereoMediaItem(
            id = "depth_${UUID.randomUUID().toString().take(8)}",
            title = title,
            subtitle = "Experimental 2D-to-3D depth map warp",
            format = StereoFormat.DEPTH_2D,
            leftUri = videoUri.toString(),
            depthUri = depthUri.toString(),
            rightUri = depthUri.toString(),
            durationMs = 0L,
            chapters = listOf(ChapterMarker("start", "Start", 0L))
        )
        clearStagedFiles()
        playItem(item)
    }

    fun loadRemoteUrl(
        leftUrl: String,
        rightUrl: String?,
        format: StereoFormat
    ) {
        val trimmedLeft = leftUrl.trim()
        if (trimmedLeft.isEmpty() || (!trimmedLeft.startsWith("http://") && !trimmedLeft.startsWith("https://"))) {
            _uiState.update { it.copy(errorBanner = "Enter a valid http:// or https:// video URL.") }
            return
        }
        val trimmedRight = rightUrl?.trim()?.takeIf { it.isNotEmpty() }
        if ((format == StereoFormat.DUAL || format == StereoFormat.DEPTH_2D) && trimmedRight == null) {
            _uiState.update { it.copy(errorBanner = "Provide a secondary stream/depth URL for ${format.label}.") }
            return
        }
        viewModelScope.launch { store.saveLastRemoteUrl(trimmedLeft) }
        val item = StereoMediaItem(
            id = "url_${UUID.randomUUID().toString().take(8)}",
            title = trimmedLeft.substringAfterLast('/').substringBefore('?').ifBlank { "Remote Stereo Stream" },
            subtitle = "Remote ${format.label} stream",
            format = format,
            leftUri = trimmedLeft,
            rightUri = trimmedRight,
            depthUri = if (format == StereoFormat.DEPTH_2D) trimmedRight else null,
            durationMs = 0L,
            chapters = listOf(ChapterMarker("start", "Start", 0L))
        )
        _uiState.update { it.copy(lastRemoteUrl = trimmedLeft) }
        playItem(item)
    }

    private fun playItem(item: StereoMediaItem) {
        _uiState.update { state ->
            val updatedRecent = (listOf(item) + state.recentMedia.filterNot { it.id == item.id }).take(10)
            state.copy(
                currentMedia = item,
                recentMedia = updatedRecent,
                isInPlayer = true,
                errorBanner = null,
                isBoosted2x = false,
                positionMs = 0L,
                durationMs = if (item.isDemo) item.durationMs else 0L
            )
        }
        syncController.setHoldBoost2x(false)
        syncController.load(item)
    }

    fun togglePlay() = syncController.togglePlay()

    fun seekToFraction(fraction: Float) {
        val dur = _uiState.value.durationMs.coerceAtLeast(1_000L)
        syncController.seekTo((fraction.coerceIn(0f, 1f) * dur).toLong())
    }

    fun seekBy(deltaMs: Long) {
        val dur = _uiState.value.durationMs.coerceAtLeast(1_000L)
        val next = (_uiState.value.positionMs + deltaMs).coerceIn(0L, dur)
        syncController.seekTo(next)
    }

    fun setPlaybackSpeed(speed: Float) {
        val safe = speed.coerceIn(0.5f, 2.0f)
        _uiState.update { it.copy(playbackSpeed = safe) }
        syncController.setPlaybackRate(safe)
        emitToast("Speed ${safe}x")
    }

    fun setHoldBoost2x(active: Boolean) {
        if (_uiState.value.isBoosted2x == active) return
        _uiState.update { it.copy(isBoosted2x = active) }
        syncController.setHoldBoost2x(active)
    }

    fun toggleMute() {
        val next = !_uiState.value.isMuted
        _uiState.update { it.copy(isMuted = next) }
        syncController.setMuted(next)
    }

    fun setVolume(vol: Float) {
        val safe = vol.coerceIn(0f, 1f)
        _uiState.update { it.copy(volume = safe, isMuted = safe == 0f) }
        syncController.setMuted(safe == 0f)
        syncController.setVolume(safe)
    }

    fun toggleLoop() {
        val next = !_uiState.value.isLooping
        _uiState.update { it.copy(isLooping = next) }
        syncController.setLooping(next)
        emitToast(if (next) "Loop enabled" else "Loop disabled")
    }

    fun toggleFullscreen() {
        _uiState.update { it.copy(isFullscreen = !it.isFullscreen) }
    }

    fun setFullscreen(enabled: Boolean) {
        _uiState.update { it.copy(isFullscreen = enabled) }
    }

    fun toggleControlsLock() {
        val next = !_uiState.value.isControlsLocked
        _uiState.update { it.copy(isControlsLocked = next) }
        emitToast(if (next) "Controls locked" else "Controls unlocked")
    }

    fun setCalibrationSheetOpen(open: Boolean) {
        _uiState.update { it.copy(isCalibrationSheetOpen = open) }
    }

    fun addChapterAtCurrentPosition() {
        val state = _uiState.value
        val pos = state.positionMs
        val newMarker = ChapterMarker(
            id = "ch_${UUID.randomUUID().toString().take(6)}",
            title = "Mark ${formatTimecode(pos)}",
            timeMs = pos
        )
        val updatedChapters = (state.currentMedia.chapters + newMarker)
            .distinctBy { it.timeMs / 1000L }
            .sortedBy { it.timeMs }
        val updatedMedia = state.currentMedia.copy(chapters = updatedChapters)
        _uiState.update { s ->
            s.copy(
                currentMedia = updatedMedia,
                recentMedia = s.recentMedia.map { if (it.id == updatedMedia.id) updatedMedia else it }
            )
        }
        emitToast("Chapter saved at ${formatTimecode(pos)}")
    }

    // --- Calibration methods ---

    fun calibrate(transform: (StereoCalibration) -> StereoCalibration) {
        val updated = transform(_uiState.value.calibration)
        _uiState.update { it.copy(calibration = updated) }
        viewModelScope.launch {
            store.saveCalibration(updated)
            store.saveCalibrationForKey(_uiState.value.currentMedia.id, updated)
        }
    }

    fun setViewingMode(mode: ViewingMode) {
        calibrate { it.copy(viewingMode = mode) }
        emitToast("Mode: ${mode.label}")
    }

    fun swapEyes() {
        val current = _uiState.value.calibration.viewingMode
        val next = when (current) {
            ViewingMode.PARALLEL -> ViewingMode.CROSS_EYED
            ViewingMode.CROSS_EYED -> ViewingMode.PARALLEL
            else -> ViewingMode.CROSS_EYED
        }
        setViewingMode(next)
    }

    fun toggleGuides() {
        calibrate { it.copy(showGuides = !it.showGuides) }
    }

    fun setSurroundTheme(theme: SurroundTheme) {
        calibrate { it.copy(surroundTheme = theme) }
    }

    fun applyProfile(profile: CalibrationProfile) {
        calibrate { StereoCalibration.forProfile(profile, it) }
        emitToast("${profile.label} profile applied")
    }

    fun resetCalibration() {
        val reset = StereoCalibration()
        _uiState.update { it.copy(calibration = reset) }
        viewModelScope.launch { store.saveCalibration(reset) }
        emitToast("Stereo calibration reset")
    }

    fun dismissError() {
        _uiState.update { it.copy(errorBanner = null) }
    }

    fun clearToast() {
        _uiState.update { it.copy(statusToast = null) }
    }

    private fun emitToast(message: String) {
        _uiState.update { it.copy(statusToast = message) }
    }

    private fun persistReadPermission(uri: Uri) {
        if (uri.scheme == "content") {
            runCatching {
                getApplication<Application>().contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }
    }

    private fun cleanTitle(raw: String): String {
        return raw.substringBeforeLast('.').replace('_', ' ').ifBlank { "Stereo Video" }
    }

    override fun onCleared() {
        super.onCleared()
        syncController.release()
    }
}
