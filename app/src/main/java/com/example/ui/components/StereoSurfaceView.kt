package com.example.ui.components

import android.opengl.GLSurfaceView
import android.view.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.gl.CanvasStereoFallback
import com.example.gl.StereoRenderer
import com.example.model.StereoCalibration
import com.example.model.StereoFormat

/**
 * Reusable stereoscopic rendering viewport.
 * Uses hardware-accelerated OpenGL ES 2.0 (matching our GLSL ES 1.00 shaders cleanly
 * across hardware GPUs and emulators without ES 3.x EGL attribute mismatches) and
 * gracefully falls back to CanvasStereoFallback if GLES is unavailable or fails.
 */
@Composable
fun StereoSurfaceView(
    calibration: StereoCalibration,
    sourceFormat: StereoFormat,
    demoSceneId: Int,
    videoAspect: Float,
    isPlaying: Boolean,
    playbackRate: Float,
    isOpenGlSupported: Boolean,
    onSurfacesReady: (Surface, Surface) -> Unit,
    onFpsUpdated: (Int, String) -> Unit,
    modifier: Modifier = Modifier
) {
    var fallbackTriggered by remember { mutableStateOf(false) }

    if (!isOpenGlSupported || fallbackTriggered) {
        CanvasStereoFallback(
            calibration = calibration,
            isPlaying = isPlaying,
            playbackRate = playbackRate,
            modifier = modifier
        )
        return
    }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val renderer = remember {
        StereoRenderer(
            context = context.applicationContext,
            onSurfacesReady = onSurfacesReady,
            onFpsUpdated = onFpsUpdated,
            onGlError = { fallbackTriggered = true }
        )
    }

    LaunchedEffect(calibration, sourceFormat, demoSceneId, videoAspect, isPlaying, playbackRate) {
        renderer.calibration = calibration
        renderer.sourceFormat = sourceFormat
        renderer.demoSceneId = demoSceneId
        renderer.videoAspect = videoAspect
        renderer.isPlaying = isPlaying
        renderer.playbackRate = playbackRate
    }

    val glView = remember {
        GLSurfaceView(context).apply {
            // Match GLES 2.0 context directly to our GLSL ES 1.00 shaders to avoid
            // EGL_BAD_ATTRIBUTE context-query warnings on emulators and older GPUs.
            setEGLContextClientVersion(2)
            // Opaque RGB888 surface avoids alpha compositing mismatches on low-glare cinema bg.
            setEGLConfigChooser(8, 8, 8, 0, 0, 0)
            preserveEGLContextOnPause = false
            setRenderer(renderer)
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
        }
    }

    DisposableEffect(lifecycleOwner, glView, renderer) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> glView.onResume()
                Lifecycle.Event.ON_PAUSE -> glView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching { glView.queueEvent { renderer.release() } }
            runCatching { renderer.releaseSurfaces() }
            runCatching { glView.onPause() }
        }
    }

    AndroidView(
        factory = { glView },
        modifier = modifier
    )
}
