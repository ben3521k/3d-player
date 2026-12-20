package com.example.gl

import android.app.ActivityManager
import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Surface
import com.example.model.StereoCalibration
import com.example.model.StereoFormat
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.atomic.AtomicBoolean
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * Stereoscopic OpenGL ES renderer handling both:
 * 1. Hardware-decoded video frames via two OES external SurfaceTextures (Left/Right or Color/Depth)
 * 2. Real-time procedural 3D demo scenes with true binocular camera disparity
 *
 * Frame update lifecycle:
 * - SurfaceTexture.OnFrameAvailableListener acts like WebGL's requestVideoFrameCallback,
 *   setting atomic flags so textures are only latched on the GL thread without tearing.
 * - Call release() on unmount to free GL programs, textures, Surfaces, and SurfaceTextures.
 */
class StereoRenderer(
    private val context: Context,
    private val onSurfacesReady: (leftSurface: Surface, rightSurface: Surface) -> Unit,
    private val onFpsUpdated: (fps: Int, backend: String) -> Unit,
    private val onGlError: () -> Unit = {}
) : GLSurfaceView.Renderer {

    @Volatile var calibration: StereoCalibration = StereoCalibration()
    @Volatile var sourceFormat: StereoFormat = StereoFormat.DEMO_PATTERN
    @Volatile var demoSceneId: Int = 0
    @Volatile var videoAspect: Float = 16f / 9f
    @Volatile var isPlaying: Boolean = true
    @Volatile var playbackRate: Float = 1.0f

    private var videoProgram = 0
    private var demoProgram = 0
    private var texLeftId = 0
    private var texRightId = 0

    private var leftSurfaceTexture: SurfaceTexture? = null
    private var rightSurfaceTexture: SurfaceTexture? = null
    private var leftSurface: Surface? = null
    private var rightSurface: Surface? = null

    private val mainHandler = Handler(Looper.getMainLooper())
    private val leftFrameAvailable = AtomicBoolean(false)
    private val rightFrameAvailable = AtomicBoolean(false)

    private val leftTexMatrix = FloatArray(16)
    private val rightTexMatrix = FloatArray(16)

    private var viewportWidth = 1
    private var viewportHeight = 1
    private var backendLabel = "GLES 2.0"

    private var lastFrameNanos = SystemClock.elapsedRealtimeNanos()
    private var animTimeSec = 0f
    private var fpsCounter = 0
    private var lastFpsEmitMs = SystemClock.elapsedRealtime()

    private val quadBuffer: FloatBuffer = ByteBuffer
        .allocateDirect(8 * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply {
            put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f))
            position(0)
        }

    // Cached uniform & attribute locations for Video shader
    private var vPosLoc = 0
    private var vTexLeftLoc = 0
    private var vTexRightLoc = 0
    private var vLeftMatLoc = 0
    private var vRightMatLoc = 0
    private var vViewingModeLoc = 0
    private var vSourceFormatLoc = 0
    private var vParallaxLoc = 0
    private var vVerticalOffsetLoc = 0
    private var vRollRadLoc = 0
    private var vEyeScaleLoc = 0
    private var vEyeGapLoc = 0
    private var vVignetteLoc = 0
    private var vDepthStrengthLoc = 0
    private var vViewportAspectLoc = 0
    private var vVideoAspectLoc = 0
    private var vAspectLockLoc = 0
    private var vSurroundColorLoc = 0

    // Cached uniform & attribute locations for Demo shader
    private var dPosLoc = 0
    private var dTimeLoc = 0
    private var dSceneLoc = 0
    private var dViewingModeLoc = 0
    private var dParallaxLoc = 0
    private var dVerticalOffsetLoc = 0
    private var dRollRadLoc = 0
    private var dEyeScaleLoc = 0
    private var dEyeGapLoc = 0
    private var dVignetteLoc = 0
    private var dViewportAspectLoc = 0
    private var dAspectLockLoc = 0
    private var dSurroundColorLoc = 0

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        val versionStr = GLES20.glGetString(GLES20.GL_VERSION).orEmpty()
        backendLabel = if (versionStr.contains("3.")) "GLES 3.0" else "GLES 2.0"

        Matrix.setIdentityM(leftTexMatrix, 0)
        Matrix.setIdentityM(rightTexMatrix, 0)

        videoProgram = createProgram(StereoShaders.VERTEX_SHADER, StereoShaders.VIDEO_FRAGMENT_SHADER)
        demoProgram = createProgram(StereoShaders.VERTEX_SHADER, StereoShaders.DEMO_FRAGMENT_SHADER)
        if (demoProgram == 0) {
            Log.e("StereoRenderer", "Demo GL program unavailable, triggering 2D Canvas fallback.")
            mainHandler.post { onGlError() }
            return
        }
        cacheUniformLocations()

        // Create two external OES textures for zero-copy MediaPlayer decoding
        val textures = IntArray(2)
        GLES20.glGenTextures(2, textures, 0)
        texLeftId = textures[0]
        texRightId = textures[1]
        configureExternalTexture(texLeftId)
        configureExternalTexture(texRightId)

        leftSurfaceTexture = SurfaceTexture(texLeftId).apply {
            setOnFrameAvailableListener({ leftFrameAvailable.set(true) }, mainHandler)
        }
        rightSurfaceTexture = SurfaceTexture(texRightId).apply {
            setOnFrameAvailableListener({ rightFrameAvailable.set(true) }, mainHandler)
        }

        leftSurface = Surface(leftSurfaceTexture)
        rightSurface = Surface(rightSurfaceTexture)

        val lSurf = leftSurface
        val rSurf = rightSurface
        if (lSurf != null && rSurf != null) {
            mainHandler.post { onSurfacesReady(lSurf, rSurf) }
        }

        lastFrameNanos = SystemClock.elapsedRealtimeNanos()
        lastFpsEmitMs = SystemClock.elapsedRealtime()
        fpsCounter = 0
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewportWidth = width.coerceAtLeast(1)
        viewportHeight = height.coerceAtLeast(1)
        GLES20.glViewport(0, 0, viewportWidth, viewportHeight)
    }

    override fun onDrawFrame(gl: GL10?) {
        val nowNanos = SystemClock.elapsedRealtimeNanos()
        val deltaSec = ((nowNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, 0.1f)
        lastFrameNanos = nowNanos

        if (isPlaying) {
            animTimeSec += deltaSec * playbackRate.coerceIn(0.25f, 4.0f)
        }

        // Track FPS
        fpsCounter++
        val nowMs = SystemClock.elapsedRealtime()
        if (nowMs - lastFpsEmitMs >= 1000L) {
            val fps = (fpsCounter * 1000L / (nowMs - lastFpsEmitMs).coerceAtLeast(1L)).toInt()
            onFpsUpdated(fps, backendLabel)
            fpsCounter = 0
            lastFpsEmitMs = nowMs
        }

        // Update SurfaceTextures only when a new decoded frame is ready
        if (leftFrameAvailable.compareAndSet(true, false)) {
            runCatching {
                leftSurfaceTexture?.updateTexImage()
                leftSurfaceTexture?.getTransformMatrix(leftTexMatrix)
            }
        }
        if (rightFrameAvailable.compareAndSet(true, false)) {
            runCatching {
                rightSurfaceTexture?.updateTexImage()
                rightSurfaceTexture?.getTransformMatrix(rightTexMatrix)
            }
        }

        val cal = calibration
        val surround = cal.surroundTheme
        GLES20.glClearColor(surround.r, surround.g, surround.b, 1.0f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

        val vpAspect = viewportWidth.toFloat() / viewportHeight.toFloat()
        val rollRad = Math.toRadians(cal.rollDeg.toDouble()).toFloat()

        if (sourceFormat == StereoFormat.DEMO_PATTERN) {
            renderDemoPass(cal, vpAspect, rollRad)
        } else {
            renderVideoPass(cal, vpAspect, rollRad)
        }
    }

    private fun renderDemoPass(cal: StereoCalibration, vpAspect: Float, rollRad: Float) {
        if (demoProgram == 0) return
        GLES20.glUseProgram(demoProgram)

        quadBuffer.position(0)
        GLES20.glEnableVertexAttribArray(dPosLoc)
        GLES20.glVertexAttribPointer(dPosLoc, 2, GLES20.GL_FLOAT, false, 0, quadBuffer)

        GLES20.glUniform1f(dTimeLoc, animTimeSec)
        GLES20.glUniform1i(dSceneLoc, demoSceneId)
        GLES20.glUniform1i(dViewingModeLoc, cal.viewingMode.shaderCode)
        GLES20.glUniform1f(dParallaxLoc, cal.parallax)
        GLES20.glUniform1f(dVerticalOffsetLoc, cal.verticalOffset)
        GLES20.glUniform1f(dRollRadLoc, rollRad)
        GLES20.glUniform1f(dEyeScaleLoc, cal.eyeScale)
        GLES20.glUniform1f(dEyeGapLoc, cal.eyeGap)
        GLES20.glUniform1f(dVignetteLoc, cal.vignette)
        GLES20.glUniform1f(dViewportAspectLoc, vpAspect)
        GLES20.glUniform1i(dAspectLockLoc, if (cal.aspectLock) 1 else 0)
        GLES20.glUniform3f(dSurroundColorLoc, cal.surroundTheme.r, cal.surroundTheme.g, cal.surroundTheme.b)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(dPosLoc)
    }

    private fun renderVideoPass(cal: StereoCalibration, vpAspect: Float, rollRad: Float) {
        if (videoProgram == 0) return
        GLES20.glUseProgram(videoProgram)

        quadBuffer.position(0)
        GLES20.glEnableVertexAttribArray(vPosLoc)
        GLES20.glVertexAttribPointer(vPosLoc, 2, GLES20.GL_FLOAT, false, 0, quadBuffer)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texLeftId)
        GLES20.glUniform1i(vTexLeftLoc, 0)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texRightId)
        GLES20.glUniform1i(vTexRightLoc, 1)

        GLES20.glUniformMatrix4fv(vLeftMatLoc, 1, false, leftTexMatrix, 0)
        GLES20.glUniformMatrix4fv(vRightMatLoc, 1, false, rightTexMatrix, 0)

        GLES20.glUniform1i(vViewingModeLoc, cal.viewingMode.shaderCode)
        GLES20.glUniform1i(vSourceFormatLoc, sourceFormat.shaderCode)
        GLES20.glUniform1f(vParallaxLoc, cal.parallax)
        GLES20.glUniform1f(vVerticalOffsetLoc, cal.verticalOffset)
        GLES20.glUniform1f(vRollRadLoc, rollRad)
        GLES20.glUniform1f(vEyeScaleLoc, cal.eyeScale)
        GLES20.glUniform1f(vEyeGapLoc, cal.eyeGap)
        GLES20.glUniform1f(vVignetteLoc, cal.vignette)
        GLES20.glUniform1f(vDepthStrengthLoc, cal.depthStrength)
        GLES20.glUniform1f(vViewportAspectLoc, vpAspect)
        GLES20.glUniform1f(vVideoAspectLoc, effectiveEyeVideoAspect())
        GLES20.glUniform1i(vAspectLockLoc, if (cal.aspectLock) 1 else 0)
        GLES20.glUniform3f(vSurroundColorLoc, cal.surroundTheme.r, cal.surroundTheme.g, cal.surroundTheme.b)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(vPosLoc)
    }

    private fun effectiveEyeVideoAspect(): Float {
        val raw = videoAspect.coerceIn(0.4f, 4.0f)
        return when (sourceFormat) {
            StereoFormat.SBS -> (raw * 0.5f).coerceIn(0.5f, 3.0f)
            StereoFormat.OVER_UNDER -> (raw * 2.0f).coerceIn(0.5f, 3.0f)
            else -> raw
        }
    }

    fun setDemoClockSeconds(seconds: Float) {
        animTimeSec = seconds.coerceAtLeast(0f)
    }

    fun releaseSurfaces() {
        runCatching { leftSurface?.release() }
        runCatching { rightSurface?.release() }
        runCatching { leftSurfaceTexture?.setOnFrameAvailableListener(null); leftSurfaceTexture?.release() }
        runCatching { rightSurfaceTexture?.setOnFrameAvailableListener(null); rightSurfaceTexture?.release() }
        leftSurface = null
        rightSurface = null
        leftSurfaceTexture = null
        rightSurfaceTexture = null
    }

    fun release() {
        releaseSurfaces()
        if (texLeftId != 0 || texRightId != 0) {
            runCatching { GLES20.glDeleteTextures(2, intArrayOf(texLeftId, texRightId), 0) }
            texLeftId = 0
            texRightId = 0
        }
        if (videoProgram != 0) {
            runCatching { GLES20.glDeleteProgram(videoProgram) }
            videoProgram = 0
        }
        if (demoProgram != 0) {
            runCatching { GLES20.glDeleteProgram(demoProgram) }
            demoProgram = 0
        }
    }

    private fun configureExternalTexture(textureId: Int) {
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
    }

    private fun cacheUniformLocations() {
        vPosLoc = GLES20.glGetAttribLocation(videoProgram, "aPosition")
        vTexLeftLoc = GLES20.glGetUniformLocation(videoProgram, "uTexLeft")
        vTexRightLoc = GLES20.glGetUniformLocation(videoProgram, "uTexRight")
        vLeftMatLoc = GLES20.glGetUniformLocation(videoProgram, "uLeftTexMatrix")
        vRightMatLoc = GLES20.glGetUniformLocation(videoProgram, "uRightTexMatrix")
        vViewingModeLoc = GLES20.glGetUniformLocation(videoProgram, "uViewingMode")
        vSourceFormatLoc = GLES20.glGetUniformLocation(videoProgram, "uSourceFormat")
        vParallaxLoc = GLES20.glGetUniformLocation(videoProgram, "uParallax")
        vVerticalOffsetLoc = GLES20.glGetUniformLocation(videoProgram, "uVerticalOffset")
        vRollRadLoc = GLES20.glGetUniformLocation(videoProgram, "uRollRad")
        vEyeScaleLoc = GLES20.glGetUniformLocation(videoProgram, "uEyeScale")
        vEyeGapLoc = GLES20.glGetUniformLocation(videoProgram, "uEyeGap")
        vVignetteLoc = GLES20.glGetUniformLocation(videoProgram, "uVignette")
        vDepthStrengthLoc = GLES20.glGetUniformLocation(videoProgram, "uDepthStrength")
        vViewportAspectLoc = GLES20.glGetUniformLocation(videoProgram, "uViewportAspect")
        vVideoAspectLoc = GLES20.glGetUniformLocation(videoProgram, "uVideoAspect")
        vAspectLockLoc = GLES20.glGetUniformLocation(videoProgram, "uAspectLock")
        vSurroundColorLoc = GLES20.glGetUniformLocation(videoProgram, "uSurroundColor")

        dPosLoc = GLES20.glGetAttribLocation(demoProgram, "aPosition")
        dTimeLoc = GLES20.glGetUniformLocation(demoProgram, "uTime")
        dSceneLoc = GLES20.glGetUniformLocation(demoProgram, "uDemoScene")
        dViewingModeLoc = GLES20.glGetUniformLocation(demoProgram, "uViewingMode")
        dParallaxLoc = GLES20.glGetUniformLocation(demoProgram, "uParallax")
        dVerticalOffsetLoc = GLES20.glGetUniformLocation(demoProgram, "uVerticalOffset")
        dRollRadLoc = GLES20.glGetUniformLocation(demoProgram, "uRollRad")
        dEyeScaleLoc = GLES20.glGetUniformLocation(demoProgram, "uEyeScale")
        dEyeGapLoc = GLES20.glGetUniformLocation(demoProgram, "uEyeGap")
        dVignetteLoc = GLES20.glGetUniformLocation(demoProgram, "uVignette")
        dViewportAspectLoc = GLES20.glGetUniformLocation(demoProgram, "uViewportAspect")
        dAspectLockLoc = GLES20.glGetUniformLocation(demoProgram, "uAspectLock")
        dSurroundColorLoc = GLES20.glGetUniformLocation(demoProgram, "uSurroundColor")
    }

    private fun createProgram(vertexSrc: String, fragmentSrc: String): Int {
        val vert = compileShader(GLES20.GL_VERTEX_SHADER, vertexSrc)
        val frag = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentSrc)
        if (vert == 0 || frag == 0) return 0
        val program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, vert)
        GLES20.glAttachShader(program, frag)
        GLES20.glLinkProgram(program)
        val linkStatus = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linkStatus, 0)
        if (linkStatus[0] == 0) {
            Log.e("StereoRenderer", "Link failed: ${GLES20.glGetProgramInfoLog(program)}")
            GLES20.glDeleteProgram(program)
            return 0
        }
        GLES20.glDeleteShader(vert)
        GLES20.glDeleteShader(frag)
        return program
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, src)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            Log.e("StereoRenderer", "Shader compile failed: ${GLES20.glGetShaderInfoLog(shader)}")
            GLES20.glDeleteShader(shader)
            return 0
        }
        return shader
    }

    companion object {
        fun isOpenGlEsSupported(context: Context): Boolean {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val req = am?.deviceConfigurationInfo?.reqGlEsVersion ?: 0
            return req >= 0x20000
        }

        fun detectGlEsVersion(context: Context): Int {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val req = am?.deviceConfigurationInfo?.reqGlEsVersion ?: 0x20000
            return if (req >= 0x30000) 3 else 2
        }
    }
}
