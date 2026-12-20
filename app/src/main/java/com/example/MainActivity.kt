package com.example

import android.app.PictureInPictureParams
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.AppTab
import com.example.ui.queryDisplayName
import com.example.ui.screens.CalibrateTabScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.PlayerScreen
import com.example.ui.screens.SourcesScreen
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.OpticalCyanDim
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.StereoViewTheme
import com.example.ui.theme.SurfaceBase
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.viewmodel.StereoPlayerViewModel
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {

    private var inPipModeState = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }

        setContent {
            StereoViewTheme {
                val vm: StereoPlayerViewModel = viewModel()
                val state by vm.uiState.collectAsStateWithLifecycle()
                val inPip by inPipModeState

                // Sync fullscreen orientation and immersive system bars
                LaunchedEffect(state.isInPlayer, state.isFullscreen) {
                    val controller = WindowCompat.getInsetsController(window, window.decorView)
                    if (state.isInPlayer && state.isFullscreen) {
                        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                        controller.systemBarsBehavior =
                            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                        controller.hide(WindowInsetsCompat.Type.systemBars())
                    } else {
                        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                        controller.show(WindowInsetsCompat.Type.systemBars())
                    }
                }

                // Auto-clear transient status toast
                LaunchedEffect(state.statusToast) {
                    if (state.statusToast != null) {
                        delay(1800L)
                        vm.clearToast()
                    }
                }

                StereoViewApp(
                    vm = vm,
                    inPipMode = inPip,
                    onEnterPip = { enterStereoPip() }
                )
            }
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPipModeState.value = isInPictureInPictureMode
    }

    private fun enterStereoPip() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                val params = PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(16, 9))
                    .build()
                enterPictureInPictureMode(params)
            }
        }
    }
}

@Composable
private fun StereoViewApp(
    vm: StereoPlayerViewModel,
    inPipMode: Boolean,
    onEnterPip: () -> Unit
) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // Zero-permission SAF video document pickers (Play Policy compliant)
    val sbsPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let { vm.loadSBS(it, queryDisplayName(context, it)) }
    }
    val ouPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let { vm.loadOverUnder(it, queryDisplayName(context, it)) }
    }
    val dualLeftPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let { vm.stageLeftFile(it, queryDisplayName(context, it)) }
    }
    val dualRightPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let { vm.stageRightFile(it, queryDisplayName(context, it)) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid)
    ) {
        if (state.isInPlayer) {
            PlayerScreen(
                state = state,
                inPipMode = inPipMode,
                onBack = { vm.closePlayer() },
                onSurfacesReady = vm::onSurfacesReady,
                onFpsUpdated = vm::onFpsUpdated,
                onTogglePlay = vm::togglePlay,
                onSeekBy = vm::seekBy,
                onSeekFraction = vm::seekToFraction,
                onSetSpeed = vm::setPlaybackSpeed,
                onSetHoldBoost2x = vm::setHoldBoost2x,
                onToggleMute = vm::toggleMute,
                onSetVolume = vm::setVolume,
                onToggleLoop = vm::toggleLoop,
                onAddChapter = vm::addChapterAtCurrentPosition,
                onToggleFullscreen = vm::toggleFullscreen,
                onEnterPip = onEnterPip,
                onToggleLock = vm::toggleControlsLock,
                onSwapEyes = vm::swapEyes,
                onToggleGuides = vm::toggleGuides,
                onSetViewingMode = vm::setViewingMode,
                onOpenCalibrationSheet = vm::setCalibrationSheetOpen,
                onUpdateCalibration = vm::calibrate,
                onApplyProfile = vm::applyProfile,
                onResetCalibration = vm::resetCalibration,
                onDismissError = vm::dismissError
            )
        } else {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 600.dp

                if (useRail) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.safeDrawing)
                    ) {
                        NavigationRail(
                            containerColor = SurfaceBase,
                            contentColor = TextPrimary,
                            modifier = Modifier.fillMaxHeight()
                        ) {
                            AppTab.entries.forEach { tab ->
                                val selected = state.activeTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { vm.selectTab(tab) },
                                    icon = { TabIcon(tab, selected) },
                                    label = { Text(tab.label) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = OpticalCyan,
                                        selectedTextColor = OpticalCyan,
                                        indicatorColor = OpticalCyanDim,
                                        unselectedIconColor = TextMuted,
                                        unselectedTextColor = TextMuted
                                    )
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            TabHostContent(
                                state = state,
                                vm = vm,
                                onPickSbs = { sbsPicker.launch(arrayOf("video/*")) },
                                onPickOu = { ouPicker.launch(arrayOf("video/*")) },
                                onPickDualLeft = { dualLeftPicker.launch(arrayOf("video/*")) },
                                onPickDualRight = { dualRightPicker.launch(arrayOf("video/*")) },
                                modifier = Modifier.widthIn(max = 840.dp)
                            )
                        }
                    }
                } else {
                    Scaffold(
                        containerColor = ObsidianVoid,
                        contentWindowInsets = WindowInsets.safeDrawing,
                        bottomBar = {
                            Column {
                                // Subtle mini-bar to jump straight back into active player
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(SurfaceElevated)
                                        .border(0.5.dp, OutlineSubtle)
                                        .clickable { vm.openPlayerWithCurrent() }
                                        .padding(horizontal = 16.dp, vertical = 10.dp)
                                        .testTag("mini_player_bar"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(OpticalCyanDim),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.PlayArrow,
                                                contentDescription = null,
                                                tint = OpticalCyan,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Column {
                                            Text(
                                                text = state.currentMedia.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = TextPrimary,
                                                maxLines = 1
                                            )
                                            Text(
                                                text = "Tap to open ${state.currentMedia.format.shortLabel} player",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = OpticalCyan
                                            )
                                        }
                                    }
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = "Open player",
                                        tint = OpticalCyan
                                    )
                                }

                                NavigationBar(
                                    containerColor = SurfaceBase,
                                    contentColor = TextPrimary
                                ) {
                                    AppTab.entries.forEach { tab ->
                                        val selected = state.activeTab == tab
                                        NavigationBarItem(
                                            selected = selected,
                                            onClick = { vm.selectTab(tab) },
                                            icon = { TabIcon(tab, selected) },
                                            label = { Text(tab.label) },
                                            colors = NavigationBarItemDefaults.colors(
                                                selectedIconColor = OpticalCyan,
                                                selectedTextColor = OpticalCyan,
                                                indicatorColor = OpticalCyanDim,
                                                unselectedIconColor = TextMuted,
                                                unselectedTextColor = TextMuted
                                            ),
                                            modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                                        )
                                    }
                                }
                            }
                        }
                    ) { innerPadding ->
                        TabHostContent(
                            state = state,
                            vm = vm,
                            onPickSbs = { sbsPicker.launch(arrayOf("video/*")) },
                            onPickOu = { ouPicker.launch(arrayOf("video/*")) },
                            onPickDualLeft = { dualLeftPicker.launch(arrayOf("video/*")) },
                            onPickDualRight = { dualRightPicker.launch(arrayOf("video/*")) },
                            modifier = Modifier.padding(innerPadding)
                        )
                    }
                }
            }
        }

        // Transient floating status pill toast
        AnimatedVisibility(
            visible = state.statusToast != null && !inPipMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(top = 18.dp)
        ) {
            state.statusToast?.let { toast ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(SurfaceElevated.copy(alpha = 0.94f))
                        .border(1.dp, OpticalCyan.copy(alpha = 0.4f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = toast,
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun TabHostContent(
    state: com.example.viewmodel.StereoUiState,
    vm: StereoPlayerViewModel,
    onPickSbs: () -> Unit,
    onPickOu: () -> Unit,
    onPickDualLeft: () -> Unit,
    onPickDualRight: () -> Unit,
    modifier: Modifier = Modifier
) {
    when (state.activeTab) {
        AppTab.HOME -> HomeScreen(
            state = state,
            onPlayDemo = vm::loadDemo,
            onQuickPickSbs = onPickSbs,
            onQuickPickOverUnder = onPickOu,
            onOpenSources = { vm.selectTab(AppTab.SOURCES) },
            onOpenCalibrate = { vm.selectTab(AppTab.CALIBRATE) },
            onResumeCurrent = vm::openPlayerWithCurrent,
            modifier = modifier
        )
        AppTab.SOURCES -> SourcesScreen(
            state = state,
            onPickSbs = onPickSbs,
            onPickOverUnder = onPickOu,
            onPickDualLeft = onPickDualLeft,
            onPickDualRight = onPickDualRight,
            onLaunchDual = vm::loadDual,
            onLaunchDepth = vm::loadDepth2D,
            onClearStaged = vm::clearStagedFiles,
            onLoadRemoteUrl = vm::loadRemoteUrl,
            modifier = modifier
        )
        AppTab.CALIBRATE -> CalibrateTabScreen(
            state = state,
            onSurfacesReady = { _, _ -> },
            onFpsUpdated = vm::onFpsUpdated,
            onUpdateCalibration = vm::calibrate,
            onApplyProfile = vm::applyProfile,
            onReset = vm::resetCalibration,
            onSwapEyes = vm::swapEyes,
            modifier = modifier
        )
    }
}

@Composable
private fun TabIcon(tab: AppTab, selected: Boolean) {
    val icon = when (tab) {
        AppTab.HOME -> if (selected) Icons.Rounded.Home else Icons.Outlined.Home
        AppTab.SOURCES -> if (selected) Icons.Rounded.VideoLibrary else Icons.Outlined.VideoLibrary
        AppTab.CALIBRATE -> if (selected) Icons.Rounded.Tune else Icons.Outlined.Tune
    }
    Icon(imageVector = icon, contentDescription = tab.label)
}
