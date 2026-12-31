// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers.wallpaper.gl

import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES30
import android.opengl.GLUtils
import android.opengl.Matrix
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import android.view.Choreographer
import android.view.Surface
import android.view.SurfaceHolder
import io.github.ultimatewallpapers.data.model.BackdropMode
import io.github.ultimatewallpapers.data.model.EffectiveVisualConfig
import io.github.ultimatewallpapers.data.model.FilterConfig
import io.github.ultimatewallpapers.data.model.FitMode
import io.github.ultimatewallpapers.data.model.FramingConfig
import io.github.ultimatewallpapers.data.model.TransitionMode
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Dedicated-thread OpenGL ES 3.0 renderer shared by both UltimateWallpaperService and the
 * real-time Preview & Framing editor so preview rendering is pixel-identical to the wallpaper.
 *
 * Features:
 * - Static photos via GL_TEXTURE_2D (on-demand rendering: 0% CPU/GPU when idle)
 * - Hardware-decoded videos via GL_TEXTURE_EXTERNAL_OES + SurfaceTexture
 * - Isotropic coordinate transforms (zoom 0.25x..5x, pan X/Y, rotation, Crop/Fit/Stretch, opt-in parallax)
 * - GPU Ambient Blur backdrop (multi-pass Dual-Kawase FBO pyramid, works for both photos & live videos)
 * - Optional progressive isotropic edge feathering on foreground media
 * - Optional post-process filters (brightness, contrast, saturation, blur, vignette)
 * - Optional FBO Crossfade transition between any combination of photo/video media
 */
class WallpaperGlRenderer(
    private val tag: String = "WallpaperGlRenderer",
    private val onVideoSurfaceReady: (Surface) -> Unit,
    private val onVideoSurfaceDestroyed: () -> Unit,
) {
    private enum class ActiveSource { NONE, PHOTO, VIDEO }

    private val glThread = HandlerThread("UW-GL-Thread").apply { start() }
    private val glHandler = Handler(glThread.looper)

    private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
    private var eglConfig: EGLConfig? = null

    private var surfaceWidth = 1080
    private var surfaceHeight = 2424

    private var photoProgram = 0
    private var videoProgram = 0
    private var overlayProgram = 0
    private var kawaseDownProgram = 0
    private var kawaseUpProgram = 0
    private var backdropCompositeProgram = 0
    private var photoTextureId = 0
    private var videoTextureId = 0

    // Lazily created multi-pass Dual-Kawase FBO pyramid (1/4, 1/8, 1/16, 1/32, 1/64 surface resolution)
    private val blurFboIds = IntArray(BLUR_PYRAMID_LEVELS)
    private val blurTexIds = IntArray(BLUR_PYRAMID_LEVELS)
    private val blurWidths = IntArray(BLUR_PYRAMID_LEVELS)
    private val blurHeights = IntArray(BLUR_PYRAMID_LEVELS)
    private var blurBaseWidth = 0
    private var blurBaseHeight = 0
    private var blurFbosReady = false
    private val blurPassOffsets = FloatArray(BLUR_PYRAMID_LEVELS - 1)

    // Physical isotropic half-extents of the last foreground quad (aligned with quad X/Y axes)
    private var lastQuadHalfX = 1f
    private var lastQuadHalfY = 1f

    // Lazily created FBOs for smooth GPU transitions across Photo/Video combinations
    private var snapshotFboId = 0
    private var snapshotTexId = 0
    private var snapshotWidth = 0
    private var snapshotHeight = 0
    private var transitionNewFboId = 0
    private var transitionNewTexId = 0
    private var transitionNewWidth = 0
    private var transitionNewHeight = 0
    private var hasValidSnapshot = false
    private var crossfadeArmed = false
    private var crossfadeActive = false
    private var armedTransitionMode = TransitionMode.CROSSFADE
    private var activeTransitionMode = TransitionMode.CROSSFADE
    private var lastResolvedRandomMode: TransitionMode? = null
    private var crossfadeStartMs = 0L
    private var crossfadeDurationMs = 350L

    private var videoSurfaceTexture: SurfaceTexture? = null
    private var videoSurface: Surface? = null

    private var activeSource = ActiveSource.NONE
    private var mediaWidth = 0
    private var mediaHeight = 0
    private var mediaUnappliedRotation = 0
    private var videoFrameAvailable = false
    private var awaitingFirstVideoFrame = false
    private var videoFirstFrameRendered = false
    private var videoFrameConsumedWhileWaiting = false
    private var lastVideoFrameAvailableMs = 0L
    private var videoLoadGeneration = 0L

    private var visualConfig = EffectiveVisualConfig(FramingConfig(), FilterConfig())
    private var parallaxOffset = 0.5f

    private val renderScheduled = AtomicBoolean(false)
    private val released = AtomicBoolean(false)

    // Pre-allocated matrices & buffers (zero per-frame GC pressure)
    private val identityMatrix = FloatArray(16).apply { Matrix.setIdentityM(this, 0) }
    private val mvpMatrix = FloatArray(16)
    private val projMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val photoTexMatrix = FloatArray(16).apply {
        Matrix.setIdentityM(this, 0)
        Matrix.translateM(this, 0, 0f, 1f, 0f)
        Matrix.scaleM(this, 0, 1f, -1f, 1f)
    }
    private val videoTexMatrix = FloatArray(16).apply { Matrix.setIdentityM(this, 0) }

    // Interleaved quad: (x, y, u, v) for triangle strip
    private val quadVertices: FloatBuffer = ByteBuffer
        .allocateDirect(4 * 4 * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply {
            put(
                floatArrayOf(
                    -1f, -1f, 0f, 0f,
                     1f, -1f, 1f, 0f,
                    -1f,  1f, 0f, 1f,
                     1f,  1f, 1f, 1f,
                )
            )
            position(0)
        }

    private val crossfadeFrameCallback = Choreographer.FrameCallback {
        if (!released.get() && crossfadeActive) {
            renderFrame()
        }
    }

    fun onSurfaceCreated(holder: SurfaceHolder) {
        onSurfaceCreated(holder.surface)
    }

    fun onSurfaceCreated(surface: Surface) {
        if (released.get()) return
        glHandler.post {
            if (!surface.isValid) return@post
            initEgl(surface)
            initGlObjects()
            renderFrame()
        }
    }

    fun onSurfaceChanged(width: Int, height: Int) {
        if (released.get()) return
        glHandler.post {
            val newW = width.coerceAtLeast(1)
            val newH = height.coerceAtLeast(1)
            val isResized = newW != surfaceWidth || newH != surfaceHeight
            if (isResized) {
                surfaceWidth = newW
                surfaceHeight = newH
                releaseSnapshotFbo()
                releaseTransitionNewFbo()
                releaseBlurFbos()
                cancelCrossfadeInternal()
            }
            if (eglDisplay != EGL14.EGL_NO_DISPLAY && eglSurface != EGL14.EGL_NO_SURFACE) {
                GLES30.glViewport(0, 0, surfaceWidth, surfaceHeight)
            }
            renderFrame()
            // The first frame after a resize still lands in a buffer of the old size, which left the picture
            // stuck in a corner until something else redrew it. The swap brings a buffer of the right size.
            if (isResized) renderFrame()
        }
    }

    fun onSurfaceDestroyed() {
        glHandler.post {
            cancelCrossfadeInternal()
            releaseVideoSurface()
            releaseGlAndEgl()
        }
    }

    /**
     * Snapshots the currently rendered frame into an off-screen FBO so the next media
     * can transition smoothly over it. No-op if nothing is displayed yet or if mode is CUT.
     */
    fun armCrossfade(
        durationMs: Int,
        transitionMode: TransitionMode = TransitionMode.CROSSFADE,
    ) {
        if (released.get() || durationMs <= 0 || transitionMode == TransitionMode.CUT) return
        glHandler.post {
            if (!captureCurrentFrameToSnapshot()) return@post
            armedTransitionMode = transitionMode
            crossfadeArmed = true
            crossfadeActive = false
            crossfadeDurationMs = durationMs.toLong().coerceIn(100L, 1500L)
        }
    }

    private fun captureCurrentFrameToSnapshot(): Boolean {
        if (eglDisplay == EGL14.EGL_NO_DISPLAY || eglSurface == EGL14.EGL_NO_SURFACE) return false
        if (awaitingFirstVideoFrame && hasValidSnapshot) {
            // Keep the already-captured previous frame instead of overwriting with blank video
            return true
        }
        if (activeSource == ActiveSource.NONE || mediaWidth <= 0 || mediaHeight <= 0) return false

        if (activeSource == ActiveSource.VIDEO) {
            drainPendingVideoFrame()
        }

        ensureSnapshotFbo()
        if (snapshotFboId == 0 || snapshotTexId == 0) return false

        renderSceneToFramebuffer(
            targetFboId = snapshotFboId,
            targetWidth = snapshotWidth,
            targetHeight = snapshotHeight,
        )
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glViewport(0, 0, surfaceWidth, surfaceHeight)

        hasValidSnapshot = true
        return true
    }

    fun showPhoto(bitmap: Bitmap, config: EffectiveVisualConfig) {
        if (released.get()) {
            bitmap.recycle()
            return
        }
        glHandler.post {
            if (eglDisplay == EGL14.EGL_NO_DISPLAY || photoTextureId == 0) {
                bitmap.recycle()
                return@post
            }
            videoLoadGeneration++
            visualConfig = config
            mediaWidth = bitmap.width
            mediaHeight = bitmap.height
            mediaUnappliedRotation = 0
            activeSource = ActiveSource.PHOTO
            awaitingFirstVideoFrame = false
            videoFirstFrameRendered = false
            videoFrameConsumedWhileWaiting = false

            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, photoTextureId)
            GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
            bitmap.recycle()

            if (crossfadeArmed) {
                startArmedCrossfadeIfReady()
            } else {
                hasValidSnapshot = false
            }
            renderFrame()
        }
    }

    fun prepareForVideo(config: EffectiveVisualConfig, holdPreviousFrame: Boolean = true) {
        if (released.get()) return
        glHandler.post {
            // Snapshot the previous photo/video frame BEFORE clearing state so there is 0ms of black screen
            // while Media3 opens the file and decodes Frame #1 (works for both CUT and CROSSFADE modes).
            if (holdPreviousFrame && !crossfadeArmed) {
                captureCurrentFrameToSnapshot()
            }
            videoLoadGeneration++
            visualConfig = config
            activeSource = ActiveSource.VIDEO
            mediaWidth = 0
            mediaHeight = 0
            mediaUnappliedRotation = 0
            awaitingFirstVideoFrame = true
            videoFirstFrameRendered = false
            videoFrameConsumedWhileWaiting = false
            lastVideoFrameAvailableMs = 0L
            videoFrameAvailable = false
            if (videoSurface == null && videoTextureId != 0) {
                createVideoSurface()
            } else {
                videoSurface?.let { onVideoSurfaceReady(it) }
            }
            renderFrame()
        }
    }

    fun onVideoFirstFrameRendered() {
        if (released.get()) return
        glHandler.post {
            if (activeSource != ActiveSource.VIDEO) return@post
            videoFirstFrameRendered = true
            val gen = videoLoadGeneration
            tryCompleteVideoReadyTransition(fromFreshFrameCallback = false)
            if (awaitingFirstVideoFrame) {
                // Safety fallback: if Frame #1 was consumed slightly before our recency window
                // (e.g. paused single-frame seek), reveal cleanly after 80ms so we never freeze on snapshot.
                glHandler.postDelayed({
                    if (!released.get() &&
                        activeSource == ActiveSource.VIDEO &&
                        videoLoadGeneration == gen &&
                        awaitingFirstVideoFrame &&
                        mediaWidth > 0 &&
                        mediaHeight > 0
                    ) {
                        completeVideoReadyTransitionNow()
                        requestRenderInternal()
                    }
                }, 80L)
            }
            requestRenderInternal()
        }
    }

    fun onVideoSizeChanged(width: Int, height: Int, unappliedRotationDegrees: Int = 0) {
        if (released.get() || width <= 0 || height <= 0) return
        glHandler.post {
            mediaWidth = width
            mediaHeight = height
            mediaUnappliedRotation = unappliedRotationDegrees
            tryCompleteVideoReadyTransition(fromFreshFrameCallback = false)
            requestRenderInternal()
        }
    }

    private fun tryCompleteVideoReadyTransition(fromFreshFrameCallback: Boolean) {
        if (!awaitingFirstVideoFrame) return
        if (!videoFirstFrameRendered || mediaWidth <= 0 || mediaHeight <= 0) return

        val now = SystemClock.uptimeMillis()
        val recentlyConsumedFrame = videoFrameConsumedWhileWaiting &&
            (now - lastVideoFrameAvailableMs) <= 120L
        if (fromFreshFrameCallback || videoFrameAvailable || recentlyConsumedFrame) {
            completeVideoReadyTransitionNow()
        }
    }

    private fun completeVideoReadyTransitionNow() {
        awaitingFirstVideoFrame = false
        videoFrameConsumedWhileWaiting = false
        if (crossfadeArmed) {
            startArmedCrossfadeIfReady()
        } else {
            // Clean instant cut directly from held previous frame to Frame #1 of new video
            hasValidSnapshot = false
        }
    }

    fun clearToBackdrop(config: EffectiveVisualConfig) {
        if (released.get()) return
        glHandler.post {
            videoLoadGeneration++
            cancelCrossfadeInternal()
            visualConfig = config
            activeSource = ActiveSource.NONE
            awaitingFirstVideoFrame = false
            videoFirstFrameRendered = false
            videoFrameConsumedWhileWaiting = false
            renderFrame()
        }
    }

    fun updateVisualConfig(config: EffectiveVisualConfig) {
        if (released.get()) return
        glHandler.post {
            visualConfig = config
            requestRenderInternal()
        }
    }

    fun updateParallaxOffset(xOffset: Float) {
        if (released.get()) return
        val clamped = xOffset.coerceIn(0f, 1f)
        glHandler.post {
            if (parallaxOffset == clamped) return@post
            parallaxOffset = clamped
            if (visualConfig.framing.parallaxEnabled && activeSource != ActiveSource.NONE) {
                requestRenderInternal()
            }
        }
    }

    fun requestRender() {
        if (released.get()) return
        if (renderScheduled.compareAndSet(false, true)) {
            glHandler.post {
                renderScheduled.set(false)
                renderFrame()
            }
        }
    }

    private fun requestRenderInternal() {
        if (renderScheduled.compareAndSet(false, true)) {
            glHandler.post {
                renderScheduled.set(false)
                renderFrame()
            }
        }
    }

    fun release() {
        if (!released.compareAndSet(false, true)) return
        glHandler.post {
            cancelCrossfadeInternal()
            releaseVideoSurface()
            releaseGlAndEgl()
            glThread.quitSafely()
        }
    }

    private fun startArmedCrossfadeIfReady() {
        if (crossfadeArmed && hasValidSnapshot) {
            crossfadeArmed = false
            crossfadeActive = true
            activeTransitionMode = resolveTransitionMode(armedTransitionMode)
            crossfadeStartMs = SystemClock.uptimeMillis()
        }
    }

    private fun resolveTransitionMode(requested: TransitionMode): TransitionMode {
        if (requested != TransitionMode.RANDOM) {
            return if (requested in ANIMATED_TRANSITIONS) requested else TransitionMode.CROSSFADE
        }
        val candidates = ANIMATED_TRANSITIONS.filter { it != lastResolvedRandomMode }
        val picked = candidates[Random.nextInt(candidates.size)]
        lastResolvedRandomMode = picked
        return picked
    }

    private fun cancelCrossfadeInternal() {
        runCatching { Choreographer.getInstance().removeFrameCallback(crossfadeFrameCallback) }
        crossfadeArmed = false
        crossfadeActive = false
        hasValidSnapshot = false
    }

    private fun initEgl(surface: Surface) {
        releaseGlAndEgl()

        eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        if (eglDisplay == EGL14.EGL_NO_DISPLAY) {
            Log.e(tag, "Unable to get EGL14 display")
            return
        }
        val version = IntArray(2)
        if (!EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) {
            Log.e(tag, "Unable to initialize EGL14")
            return
        }

        val configAttribs = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_NONE,
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        EGL14.eglChooseConfig(eglDisplay, configAttribs, 0, configs, 0, 1, numConfigs, 0)
        eglConfig = configs[0] ?: run {
            Log.e(tag, "Unable to choose EGLConfig")
            return
        }

        val contextAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE)
        eglContext = EGL14.eglCreateContext(eglDisplay, eglConfig, EGL14.EGL_NO_CONTEXT, contextAttribs, 0)
        if (eglContext == EGL14.EGL_NO_CONTEXT) {
            val fallbackAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
            eglContext = EGL14.eglCreateContext(eglDisplay, eglConfig, EGL14.EGL_NO_CONTEXT, fallbackAttribs, 0)
        }

        val surfaceAttribs = intArrayOf(EGL14.EGL_NONE)
        eglSurface = EGL14.eglCreateWindowSurface(eglDisplay, eglConfig, surface, surfaceAttribs, 0)
        if (eglSurface == EGL14.EGL_NO_SURFACE) {
            Log.e(tag, "Unable to create EGL window surface")
            return
        }

        if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) {
            Log.e(tag, "eglMakeCurrent failed")
            return
        }

        EGL14.eglSwapInterval(eglDisplay, 1)
    }

    private fun initGlObjects() {
        if (eglDisplay == EGL14.EGL_NO_DISPLAY || eglSurface == EGL14.EGL_NO_SURFACE) return

        photoProgram = createProgram(VERTEX_SHADER, PHOTO_FRAGMENT_SHADER)
        videoProgram = createProgram(VERTEX_SHADER, VIDEO_FRAGMENT_SHADER)
        overlayProgram = createProgram(OVERLAY_VERTEX_SHADER, OVERLAY_FRAGMENT_SHADER)
        kawaseDownProgram = createProgram(OVERLAY_VERTEX_SHADER, KAWASE_DOWN_FRAGMENT_SHADER)
        kawaseUpProgram = createProgram(OVERLAY_VERTEX_SHADER, KAWASE_UP_FRAGMENT_SHADER)
        backdropCompositeProgram = createProgram(OVERLAY_VERTEX_SHADER, BACKDROP_COMPOSITE_FRAGMENT_SHADER)

        val textures = IntArray(2)
        GLES30.glGenTextures(2, textures, 0)
        photoTextureId = textures[0]
        videoTextureId = textures[1]

        configureLinearClampTexture(GLES30.GL_TEXTURE_2D, photoTextureId)
        configureLinearClampTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, videoTextureId)

        createVideoSurface()
    }

    private fun configureLinearClampTexture(target: Int, texId: Int) {
        GLES30.glBindTexture(target, texId)
        GLES30.glTexParameteri(target, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(target, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(target, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(target, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glBindTexture(target, 0)
    }

    private fun ensureSnapshotFbo() {
        if (snapshotFboId != 0 && snapshotWidth == surfaceWidth && snapshotHeight == surfaceHeight) {
            return
        }
        releaseSnapshotFbo()

        snapshotWidth = surfaceWidth.coerceAtLeast(1)
        snapshotHeight = surfaceHeight.coerceAtLeast(1)

        val tex = IntArray(1)
        GLES30.glGenTextures(1, tex, 0)
        snapshotTexId = tex[0]
        configureLinearClampTexture(GLES30.GL_TEXTURE_2D, snapshotTexId)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, snapshotTexId)
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D,
            0,
            GLES30.GL_RGBA,
            snapshotWidth,
            snapshotHeight,
            0,
            GLES30.GL_RGBA,
            GLES30.GL_UNSIGNED_BYTE,
            null,
        )
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)

        val fbo = IntArray(1)
        GLES30.glGenFramebuffers(1, fbo, 0)
        snapshotFboId = fbo[0]
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, snapshotFboId)
        GLES30.glFramebufferTexture2D(
            GLES30.GL_FRAMEBUFFER,
            GLES30.GL_COLOR_ATTACHMENT0,
            GLES30.GL_TEXTURE_2D,
            snapshotTexId,
            0,
        )
        val status = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        if (status != GLES30.GL_FRAMEBUFFER_COMPLETE) {
            Log.w(tag, "Snapshot FBO incomplete: $status")
            releaseSnapshotFbo()
        }
    }

    private fun releaseSnapshotFbo() {
        if (snapshotFboId != 0) {
            GLES30.glDeleteFramebuffers(1, intArrayOf(snapshotFboId), 0)
            snapshotFboId = 0
        }
        if (snapshotTexId != 0) {
            GLES30.glDeleteTextures(1, intArrayOf(snapshotTexId), 0)
            snapshotTexId = 0
        }
        snapshotWidth = 0
        snapshotHeight = 0
        hasValidSnapshot = false
    }

    private fun ensureTransitionNewFbo() {
        if (transitionNewFboId != 0 && transitionNewWidth == surfaceWidth && transitionNewHeight == surfaceHeight) {
            return
        }
        releaseTransitionNewFbo()

        transitionNewWidth = surfaceWidth.coerceAtLeast(1)
        transitionNewHeight = surfaceHeight.coerceAtLeast(1)

        val tex = IntArray(1)
        GLES30.glGenTextures(1, tex, 0)
        transitionNewTexId = tex[0]
        configureLinearClampTexture(GLES30.GL_TEXTURE_2D, transitionNewTexId)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, transitionNewTexId)
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D,
            0,
            GLES30.GL_RGBA,
            transitionNewWidth,
            transitionNewHeight,
            0,
            GLES30.GL_RGBA,
            GLES30.GL_UNSIGNED_BYTE,
            null,
        )
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)

        val fbo = IntArray(1)
        GLES30.glGenFramebuffers(1, fbo, 0)
        transitionNewFboId = fbo[0]
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, transitionNewFboId)
        GLES30.glFramebufferTexture2D(
            GLES30.GL_FRAMEBUFFER,
            GLES30.GL_COLOR_ATTACHMENT0,
            GLES30.GL_TEXTURE_2D,
            transitionNewTexId,
            0,
        )
        val status = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        if (status != GLES30.GL_FRAMEBUFFER_COMPLETE) {
            Log.w(tag, "Transition new-frame FBO incomplete: $status")
            releaseTransitionNewFbo()
        }
    }

    private fun releaseTransitionNewFbo() {
        if (transitionNewFboId != 0) {
            GLES30.glDeleteFramebuffers(1, intArrayOf(transitionNewFboId), 0)
            transitionNewFboId = 0
        }
        if (transitionNewTexId != 0) {
            GLES30.glDeleteTextures(1, intArrayOf(transitionNewTexId), 0)
            transitionNewTexId = 0
        }
        transitionNewWidth = 0
        transitionNewHeight = 0
    }

    private fun ensureBlurFbos(): Boolean {
        if (blurFbosReady && blurBaseWidth == surfaceWidth && blurBaseHeight == surfaceHeight) {
            return true
        }
        releaseBlurFbos()

        blurBaseWidth = surfaceWidth.coerceAtLeast(1)
        blurBaseHeight = surfaceHeight.coerceAtLeast(1)

        GLES30.glGenFramebuffers(BLUR_PYRAMID_LEVELS, blurFboIds, 0)
        GLES30.glGenTextures(BLUR_PYRAMID_LEVELS, blurTexIds, 0)

        var div = 4
        for (i in 0 until BLUR_PYRAMID_LEVELS) {
            val w = (blurBaseWidth / div).coerceAtLeast(1)
            val h = (blurBaseHeight / div).coerceAtLeast(1)
            blurWidths[i] = w
            blurHeights[i] = h

            configureLinearClampTexture(GLES30.GL_TEXTURE_2D, blurTexIds[i])
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, blurTexIds[i])
            GLES30.glTexImage2D(
                GLES30.GL_TEXTURE_2D,
                0,
                GLES30.GL_RGBA,
                w,
                h,
                0,
                GLES30.GL_RGBA,
                GLES30.GL_UNSIGNED_BYTE,
                null,
            )
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)

            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, blurFboIds[i])
            GLES30.glFramebufferTexture2D(
                GLES30.GL_FRAMEBUFFER,
                GLES30.GL_COLOR_ATTACHMENT0,
                GLES30.GL_TEXTURE_2D,
                blurTexIds[i],
                0,
            )
            val status = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER)
            if (status != GLES30.GL_FRAMEBUFFER_COMPLETE) {
                Log.w(tag, "Blur FBO level $i (${w}x${h}) incomplete: $status")
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
                releaseBlurFbos()
                return false
            }
            div *= 2
        }

        blurFbosReady = true
        return true
    }

    private fun releaseBlurFbos() {
        val fbosToDelete = blurFboIds.filter { it != 0 }.toIntArray()
        if (fbosToDelete.isNotEmpty()) {
            GLES30.glDeleteFramebuffers(fbosToDelete.size, fbosToDelete, 0)
        }
        val texsToDelete = blurTexIds.filter { it != 0 }.toIntArray()
        if (texsToDelete.isNotEmpty()) {
            GLES30.glDeleteTextures(texsToDelete.size, texsToDelete, 0)
        }
        blurFboIds.fill(0)
        blurTexIds.fill(0)
        blurWidths.fill(0)
        blurHeights.fill(0)
        blurBaseWidth = 0
        blurBaseHeight = 0
        blurFbosReady = false
    }

    private fun createVideoSurface() {
        releaseVideoSurface()
        if (videoTextureId == 0) return

        val st = SurfaceTexture(videoTextureId)
        st.setOnFrameAvailableListener({
            videoFrameAvailable = true
            lastVideoFrameAvailableMs = SystemClock.uptimeMillis()
            if (awaitingFirstVideoFrame && videoFirstFrameRendered) {
                tryCompleteVideoReadyTransition(fromFreshFrameCallback = true)
            }
            requestRenderInternal()
        }, glHandler)
        val surf = Surface(st)
        videoSurfaceTexture = st
        videoSurface = surf
        onVideoSurfaceReady(surf)
    }

    private fun releaseVideoSurface() {
        if (videoSurface != null || videoSurfaceTexture != null) {
            onVideoSurfaceDestroyed()
        }
        videoSurface?.release()
        videoSurface = null
        videoSurfaceTexture?.setOnFrameAvailableListener(null)
        videoSurfaceTexture?.release()
        videoSurfaceTexture = null
        videoFrameAvailable = false
    }

    private fun releaseGlAndEgl() {
        if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
            releaseSnapshotFbo()
            releaseTransitionNewFbo()
            releaseBlurFbos()
            if (photoProgram != 0) {
                GLES30.glDeleteProgram(photoProgram)
                photoProgram = 0
            }
            if (videoProgram != 0) {
                GLES30.glDeleteProgram(videoProgram)
                videoProgram = 0
            }
            if (overlayProgram != 0) {
                GLES30.glDeleteProgram(overlayProgram)
                overlayProgram = 0
            }
            if (kawaseDownProgram != 0) {
                GLES30.glDeleteProgram(kawaseDownProgram)
                kawaseDownProgram = 0
            }
            if (kawaseUpProgram != 0) {
                GLES30.glDeleteProgram(kawaseUpProgram)
                kawaseUpProgram = 0
            }
            if (backdropCompositeProgram != 0) {
                GLES30.glDeleteProgram(backdropCompositeProgram)
                backdropCompositeProgram = 0
            }
            val ids = intArrayOf(photoTextureId, videoTextureId).filter { it != 0 }.toIntArray()
            if (ids.isNotEmpty()) {
                GLES30.glDeleteTextures(ids.size, ids, 0)
            }
            photoTextureId = 0
            videoTextureId = 0

            EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            if (eglSurface != EGL14.EGL_NO_SURFACE) {
                EGL14.eglDestroySurface(eglDisplay, eglSurface)
                eglSurface = EGL14.EGL_NO_SURFACE
            }
            if (eglContext != EGL14.EGL_NO_CONTEXT) {
                EGL14.eglDestroyContext(eglDisplay, eglContext)
                eglContext = EGL14.EGL_NO_CONTEXT
            }
            EGL14.eglTerminate(eglDisplay)
            eglDisplay = EGL14.EGL_NO_DISPLAY
        }
    }

    private fun drainPendingVideoFrame(): Boolean {
        val st = videoSurfaceTexture ?: return false
        if (!videoFrameAvailable) return false
        var updated = false
        runCatching {
            st.updateTexImage()
            st.getTransformMatrix(videoTexMatrix)
            updated = true
        }
        videoFrameAvailable = false
        return updated
    }

    private fun renderFrame() {
        if (eglDisplay == EGL14.EGL_NO_DISPLAY || eglSurface == EGL14.EGL_NO_SURFACE) return

        if (activeSource == ActiveSource.VIDEO) {
            val updated = drainPendingVideoFrame()
            if (updated && awaitingFirstVideoFrame) {
                videoFrameConsumedWhileWaiting = true
            }
        }

        if (awaitingFirstVideoFrame && hasValidSnapshot) {
            // Keep displaying the snapshotted previous frame cleanly (0ms black flash)
            // until Frame #1 of the new video and its dimensions are both ready.
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            GLES30.glViewport(0, 0, surfaceWidth, surfaceHeight)
            drawSnapshotOverlay(alpha = 1f)
            EGL14.eglSwapBuffers(eglDisplay, eglSurface)
            return
        }

        if (crossfadeActive && hasValidSnapshot) {
            val elapsed = (SystemClock.uptimeMillis() - crossfadeStartMs).coerceAtLeast(0L)
            val rawT = (elapsed.toFloat() / crossfadeDurationMs.toFloat()).coerceIn(0f, 1f)

            if (rawT < 0.996f) {
                ensureTransitionNewFbo()
                if (transitionNewFboId != 0 && transitionNewTexId != 0) {
                    renderSceneToFramebuffer(
                        targetFboId = transitionNewFboId,
                        targetWidth = transitionNewWidth,
                        targetHeight = transitionNewHeight,
                    )
                    GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
                    GLES30.glViewport(0, 0, surfaceWidth, surfaceHeight)
                    GLES30.glDisable(GLES30.GL_BLEND)
                    drawTransitionFrame(mode = activeTransitionMode, progress = rawT)
                } else {
                    renderSceneToFramebuffer(
                        targetFboId = 0,
                        targetWidth = surfaceWidth,
                        targetHeight = surfaceHeight,
                    )
                    val smoothT = rawT * rawT * (3f - 2f * rawT)
                    drawSnapshotOverlay(alpha = 1f - smoothT)
                }
                runCatching {
                    val choreographer = Choreographer.getInstance()
                    choreographer.removeFrameCallback(crossfadeFrameCallback)
                    choreographer.postFrameCallback(crossfadeFrameCallback)
                }
                EGL14.eglSwapBuffers(eglDisplay, eglSurface)
                return
            } else {
                crossfadeActive = false
                hasValidSnapshot = false
            }
        }

        renderSceneToFramebuffer(
            targetFboId = 0,
            targetWidth = surfaceWidth,
            targetHeight = surfaceHeight,
        )

        EGL14.eglSwapBuffers(eglDisplay, eglSurface)
    }

    private fun renderSceneToFramebuffer(
        targetFboId: Int,
        targetWidth: Int,
        targetHeight: Int,
    ) {
        val framing = visualConfig.framing
        val filters = visualConfig.filters

        val shouldDraw = when (activeSource) {
            ActiveSource.NONE -> false
            ActiveSource.PHOTO -> photoTextureId != 0 && mediaWidth > 0 && mediaHeight > 0
            ActiveSource.VIDEO -> videoTextureId != 0 && mediaWidth > 0 && mediaHeight > 0 && !awaitingFirstVideoFrame
        }

        // Pre-pass: Multi-pass Dual-Kawase ambient blur on offscreen FBO pyramid (only when active & strength > 0)
        val wantsAmbientBlur = shouldDraw &&
            framing.backdropMode == BackdropMode.AMBIENT_BLUR &&
            needsBackdropPass(framing)
        val ambientStrength = framing.ambientBlurStrength.coerceIn(0f, 1f)
        val blurredBackdropReady = wantsAmbientBlur &&
            ambientStrength > 0.001f &&
            renderAmbientBlurPyramid(framing, ambientStrength)

        // Restore explicit target framebuffer & viewport (never hardcode FBO 0 so Crossfade snapshots work cleanly)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, targetFboId)
        GLES30.glViewport(0, 0, targetWidth, targetHeight)
        GLES30.glDisable(GLES30.GL_BLEND)

        val argb = framing.backdropColorArgb
        val r = ((argb shr 16) and 0xFF) / 255f
        val g = ((argb shr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f

        GLES30.glClearColor(r, g, b, 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)

        if (!shouldDraw) return

        // Pass 1: Optional GPU ambient blurred backdrop (only when visible behind foreground)
        if (wantsAmbientBlur) {
            if (blurredBackdropReady) {
                drawBackdropComposite(
                    srcTexId = blurTexIds[0],
                    halfPixelX = 0.25f / blurWidths[0].toFloat(),
                    halfPixelY = 0.25f / blurHeights[0].toFloat(),
                    brightness = -0.14f,
                    contrast = 0.95f,
                    saturation = 1.08f,
                    vignette = 0.25f,
                )
            } else {
                // ambientBlurStrength == 0f (crisp backdrop, zero blur FBO cost) or FBO fallback
                computeCropBackdropMatrix(framing)
                drawMediaQuad(
                    cropRect = FramingBoundsMath.computeQuadCropRect(framing, mediaUnappliedRotation),
                    blurRadius = 0f,
                    brightness = -0.14f,
                    contrast = 0.95f,
                    saturation = 1.08f,
                    vignette = 0.25f,
                    edgeFeatherUvX = 0f,
                    edgeFeatherUvY = 0f,
                    toneFloor = BACKDROP_TONE_FLOOR,
                )
            }
        }

        // Pass 2: Main foreground media with full framing, filter & isotropic edge feathering pipeline
        computeMvpMatrix(framing)
        val featherStrength = framing.edgeFeatherStrength.coerceIn(0f, 1f)
        var featherUvX = 0f
        var featherUvY = 0f
        if (featherStrength > 0.001f) {
            val surfaceAspect = surfaceWidth.toFloat() / surfaceHeight.toFloat()
            val halfX = lastQuadHalfX.coerceAtLeast(0.001f)
            val halfY = lastQuadHalfY.coerceAtLeast(0.001f)
            val refHalf = minOf(halfX, halfY, minOf(surfaceAspect, 1f))
            val featherWorld = featherStrength * 0.56f * refHalf
            featherUvX = (featherWorld / (2f * halfX)).coerceAtMost(0.48f)
            featherUvY = (featherWorld / (2f * halfY)).coerceAtMost(0.48f)
        }
        drawMediaQuad(
            cropRect = FramingBoundsMath.computeQuadCropRect(framing, mediaUnappliedRotation),
            blurRadius = filters.blurStrength.coerceIn(0f, 1f) * 0.032f,
            brightness = filters.brightness,
            contrast = filters.contrast,
            saturation = filters.saturation,
            vignette = filters.vignetteStrength,
            edgeFeatherUvX = featherUvX,
            edgeFeatherUvY = featherUvY,
        )
    }

    private fun renderAmbientBlurPyramid(framing: FramingConfig, strength: Float): Boolean {
        if (kawaseDownProgram == 0 || kawaseUpProgram == 0 || backdropCompositeProgram == 0) return false
        if (!ensureBlurFbos()) return false

        val s = strength.coerceIn(0f, 1f)
        val depth: Int
        when {
            s <= 0.22f -> {
                val t = (s / 0.22f).coerceIn(0f, 1f)
                depth = 1
                blurPassOffsets[0] = 0.35f + 1.15f * t
            }
            s <= 0.45f -> {
                val t = ((s - 0.22f) / 0.23f).coerceIn(0f, 1f)
                depth = 2
                blurPassOffsets[0] = 1.10f + 0.40f * t
                blurPassOffsets[1] = 0.45f + 1.05f * t
            }
            s <= 0.72f -> {
                val t = ((s - 0.45f) / 0.27f).coerceIn(0f, 1f)
                depth = 3
                blurPassOffsets[0] = 1.20f + 0.35f * t
                blurPassOffsets[1] = 1.15f + 0.40f * t
                blurPassOffsets[2] = 0.45f + 1.15f * t
            }
            else -> {
                val t = ((s - 0.72f) / 0.28f).coerceIn(0f, 1f)
                depth = 4
                blurPassOffsets[0] = 1.30f + 0.40f * t
                blurPassOffsets[1] = 1.25f + 0.45f * t
                blurPassOffsets[2] = 1.20f + 0.50f * t
                blurPassOffsets[3] = 0.50f + 1.25f * t
            }
        }

        GLES30.glDisable(GLES30.GL_BLEND)

        // Seed pass: full-bleed rotated backdrop rendered into Level 0 (1/4 resolution)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, blurFboIds[0])
        GLES30.glViewport(0, 0, blurWidths[0], blurHeights[0])
        GLES30.glClearColor(0f, 0f, 0f, 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        computeCropBackdropMatrix(framing)
        drawMediaQuad(
            cropRect = FramingBoundsMath.computeQuadCropRect(framing, mediaUnappliedRotation),
            blurRadius = 0f,
            brightness = 0f,
            contrast = 1f,
            saturation = 1f,
            vignette = 0f,
            edgeFeatherUvX = 0f,
            edgeFeatherUvY = 0f,
        )

        // Dual-Kawase downsample chain (5-tap kernel)
        for (i in 0 until depth) {
            val dst = i + 1
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, blurFboIds[dst])
            GLES30.glViewport(0, 0, blurWidths[dst], blurHeights[dst])
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
            drawKawasePass(
                program = kawaseDownProgram,
                srcTexId = blurTexIds[i],
                halfPixelX = 0.5f / blurWidths[dst].toFloat(),
                halfPixelY = 0.5f / blurHeights[dst].toFloat(),
                offset = blurPassOffsets[i],
            )
        }

        // Dual-Kawase upsample chain (8-tap kernel) back to Level 0
        for (i in depth downTo 1) {
            val dst = i - 1
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, blurFboIds[dst])
            GLES30.glViewport(0, 0, blurWidths[dst], blurHeights[dst])
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
            drawKawasePass(
                program = kawaseUpProgram,
                srcTexId = blurTexIds[i],
                halfPixelX = 0.5f / blurWidths[dst].toFloat(),
                halfPixelY = 0.5f / blurHeights[dst].toFloat(),
                offset = blurPassOffsets[dst],
            )
        }

        return true
    }

    private fun drawKawasePass(
        program: Int,
        srcTexId: Int,
        halfPixelX: Float,
        halfPixelY: Float,
        offset: Float,
    ) {
        GLES30.glUseProgram(program)
        val posLoc = GLES30.glGetAttribLocation(program, "aPosition")
        val texLoc = GLES30.glGetAttribLocation(program, "aTexCoord")

        quadVertices.position(0)
        GLES30.glEnableVertexAttribArray(posLoc)
        GLES30.glVertexAttribPointer(posLoc, 2, GLES30.GL_FLOAT, false, 16, quadVertices)

        quadVertices.position(2)
        GLES30.glEnableVertexAttribArray(texLoc)
        GLES30.glVertexAttribPointer(texLoc, 2, GLES30.GL_FLOAT, false, 16, quadVertices)

        GLES30.glUniform2f(GLES30.glGetUniformLocation(program, "uHalfPixel"), halfPixelX, halfPixelY)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(program, "uOffset"), offset)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, srcTexId)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(program, "uTexture"), 0)

        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)

        GLES30.glDisableVertexAttribArray(posLoc)
        GLES30.glDisableVertexAttribArray(texLoc)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
    }

    private fun drawBackdropComposite(
        srcTexId: Int,
        halfPixelX: Float,
        halfPixelY: Float,
        brightness: Float,
        contrast: Float,
        saturation: Float,
        vignette: Float,
    ) {
        if (backdropCompositeProgram == 0 || srcTexId == 0) return

        GLES30.glUseProgram(backdropCompositeProgram)
        val posLoc = GLES30.glGetAttribLocation(backdropCompositeProgram, "aPosition")
        val texLoc = GLES30.glGetAttribLocation(backdropCompositeProgram, "aTexCoord")

        quadVertices.position(0)
        GLES30.glEnableVertexAttribArray(posLoc)
        GLES30.glVertexAttribPointer(posLoc, 2, GLES30.GL_FLOAT, false, 16, quadVertices)

        quadVertices.position(2)
        GLES30.glEnableVertexAttribArray(texLoc)
        GLES30.glVertexAttribPointer(texLoc, 2, GLES30.GL_FLOAT, false, 16, quadVertices)

        GLES30.glUniform2f(GLES30.glGetUniformLocation(backdropCompositeProgram, "uHalfPixel"), halfPixelX, halfPixelY)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(backdropCompositeProgram, "uBrightness"), brightness)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(backdropCompositeProgram, "uContrast"), contrast)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(backdropCompositeProgram, "uSaturation"), saturation)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(backdropCompositeProgram, "uVignette"), vignette)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(backdropCompositeProgram, "uToneFloor"), BACKDROP_TONE_FLOOR)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, srcTexId)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(backdropCompositeProgram, "uTexture"), 0)

        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)

        GLES30.glDisableVertexAttribArray(posLoc)
        GLES30.glDisableVertexAttribArray(texLoc)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
    }

    private fun needsBackdropPass(framing: FramingConfig): Boolean {
        if (framing.edgeFeatherStrength > 0.001f) return true
        if (framing.fitMode == FitMode.FIT) return true
        if (framing.zoom < 0.999f) return true
        if (abs(framing.offsetX) > 0.001f || abs(framing.offsetY) > 0.001f) return true
        if (!framing.fitAfterRotation) {
            if (abs(framing.rotationDegrees % 360f) > 0.1f) return true
        } else {
            val mod90 = abs(framing.rotationDegrees % 90f)
            if (mod90 > 0.1f && mod90 < 89.9f) return true
        }
        return false
    }

    private fun drawMediaQuad(
        cropRect: QuadCropRect,
        blurRadius: Float,
        brightness: Float,
        contrast: Float,
        saturation: Float,
        vignette: Float,
        edgeFeatherUvX: Float,
        edgeFeatherUvY: Float,
        toneFloor: Float = 0f,
    ) {
        val isVideo = activeSource == ActiveSource.VIDEO
        val program = if (isVideo) videoProgram else photoProgram
        val texTarget = if (isVideo) GLES11Ext.GL_TEXTURE_EXTERNAL_OES else GLES30.GL_TEXTURE_2D
        val texId = if (isVideo) videoTextureId else photoTextureId
        val texMatrix = if (isVideo) videoTexMatrix else photoTexMatrix
        if (program == 0 || texId == 0) return

        val swapped = (mediaUnappliedRotation % 180) != 0
        val logicalW = (if (swapped) mediaHeight else mediaWidth).coerceAtLeast(1).toFloat()
        val logicalH = (if (swapped) mediaWidth else mediaHeight).coerceAtLeast(1).toFloat()
        val aspectCorrectionX = logicalH / logicalW

        // Transform the 4 corners of cropRect through texMatrix to bound blur taps strictly inside the cropped region
        val s0 = texMatrix[0] * cropRect.uMin + texMatrix[4] * cropRect.vMin + texMatrix[12]
        val t0 = texMatrix[1] * cropRect.uMin + texMatrix[5] * cropRect.vMin + texMatrix[13]
        val s1 = texMatrix[0] * cropRect.uMax + texMatrix[4] * cropRect.vMin + texMatrix[12]
        val t1 = texMatrix[1] * cropRect.uMax + texMatrix[5] * cropRect.vMin + texMatrix[13]
        val s2 = texMatrix[0] * cropRect.uMin + texMatrix[4] * cropRect.vMax + texMatrix[12]
        val t2 = texMatrix[1] * cropRect.uMin + texMatrix[5] * cropRect.vMax + texMatrix[13]
        val s3 = texMatrix[0] * cropRect.uMax + texMatrix[4] * cropRect.vMax + texMatrix[12]
        val t3 = texMatrix[1] * cropRect.uMax + texMatrix[5] * cropRect.vMax + texMatrix[13]
        val rawMinS = minOf(minOf(s0, s1), minOf(s2, s3))
        val rawMaxS = maxOf(maxOf(s0, s1), maxOf(s2, s3))
        val rawMinT = minOf(minOf(t0, t1), minOf(t2, t3))
        val rawMaxT = maxOf(maxOf(t0, t1), maxOf(t2, t3))
        val safeMinS = (rawMinS + 0.001f).coerceIn(0.001f, 0.999f)
        val safeMaxS = (rawMaxS - 0.001f).coerceIn(safeMinS, 0.999f)
        val safeMinT = (rawMinT + 0.001f).coerceIn(0.001f, 0.999f)
        val safeMaxT = (rawMaxT - 0.001f).coerceIn(safeMinT, 0.999f)

        val enableBlend = edgeFeatherUvX > 0.0001f || edgeFeatherUvY > 0.0001f
        if (enableBlend) {
            GLES30.glEnable(GLES30.GL_BLEND)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        }

        GLES30.glUseProgram(program)

        val posLoc = GLES30.glGetAttribLocation(program, "aPosition")
        val texLoc = GLES30.glGetAttribLocation(program, "aTexCoord")

        quadVertices.position(0)
        GLES30.glEnableVertexAttribArray(posLoc)
        GLES30.glVertexAttribPointer(posLoc, 2, GLES30.GL_FLOAT, false, 16, quadVertices)

        quadVertices.position(2)
        GLES30.glEnableVertexAttribArray(texLoc)
        GLES30.glVertexAttribPointer(texLoc, 2, GLES30.GL_FLOAT, false, 16, quadVertices)

        GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(program, "uMvpMatrix"), 1, false, mvpMatrix, 0)
        GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(program, "uTexMatrix"), 1, false, texMatrix, 0)
        GLES30.glUniform4f(
            GLES30.glGetUniformLocation(program, "uCropRect"),
            cropRect.uMin,
            cropRect.vMin,
            cropRect.uMax,
            cropRect.vMax,
        )
        GLES30.glUniform4f(
            GLES30.glGetUniformLocation(program, "uTexCropBounds"),
            safeMinS,
            safeMinT,
            safeMaxS,
            safeMaxT,
        )
        GLES30.glUniform1f(GLES30.glGetUniformLocation(program, "uBlurRadius"), blurRadius)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(program, "uBlurAspectX"), aspectCorrectionX)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(program, "uBrightness"), brightness)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(program, "uContrast"), contrast)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(program, "uSaturation"), saturation)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(program, "uVignette"), vignette)
        GLES30.glUniform2f(GLES30.glGetUniformLocation(program, "uEdgeFeather"), edgeFeatherUvX, edgeFeatherUvY)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(program, "uToneFloor"), toneFloor)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(texTarget, texId)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(program, "uTexture"), 0)

        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)

        GLES30.glDisableVertexAttribArray(posLoc)
        GLES30.glDisableVertexAttribArray(texLoc)
        GLES30.glBindTexture(texTarget, 0)
        if (enableBlend) {
            GLES30.glDisable(GLES30.GL_BLEND)
        }
    }

    private fun drawSnapshotOverlay(alpha: Float) {
        if (overlayProgram == 0 || snapshotTexId == 0) return

        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

        GLES30.glUseProgram(overlayProgram)
        val posLoc = GLES30.glGetAttribLocation(overlayProgram, "aPosition")
        val texLoc = GLES30.glGetAttribLocation(overlayProgram, "aTexCoord")

        quadVertices.position(0)
        GLES30.glEnableVertexAttribArray(posLoc)
        GLES30.glVertexAttribPointer(posLoc, 2, GLES30.GL_FLOAT, false, 16, quadVertices)

        quadVertices.position(2)
        GLES30.glEnableVertexAttribArray(texLoc)
        GLES30.glVertexAttribPointer(texLoc, 2, GLES30.GL_FLOAT, false, 16, quadVertices)

        GLES30.glUniform1i(GLES30.glGetUniformLocation(overlayProgram, "uTransitionType"), TRANSITION_TYPE_SNAPSHOT_HOLD)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(overlayProgram, "uAlpha"), alpha)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(overlayProgram, "uProgress"), 0f)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, snapshotTexId)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(overlayProgram, "uTexture"), 0)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, snapshotTexId)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(overlayProgram, "uNewTexture"), 1)

        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)

        GLES30.glDisableVertexAttribArray(posLoc)
        GLES30.glDisableVertexAttribArray(texLoc)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun drawTransitionFrame(mode: TransitionMode, progress: Float) {
        if (overlayProgram == 0 || snapshotTexId == 0 || transitionNewTexId == 0) return

        val transitionType = when (mode) {
            TransitionMode.FADE_BLACK -> TRANSITION_TYPE_FADE_BLACK
            TransitionMode.ZOOM_FADE -> TRANSITION_TYPE_ZOOM_FADE
            TransitionMode.SLIDE -> TRANSITION_TYPE_SLIDE
            else -> TRANSITION_TYPE_CROSSFADE
        }

        GLES30.glUseProgram(overlayProgram)
        val posLoc = GLES30.glGetAttribLocation(overlayProgram, "aPosition")
        val texLoc = GLES30.glGetAttribLocation(overlayProgram, "aTexCoord")

        quadVertices.position(0)
        GLES30.glEnableVertexAttribArray(posLoc)
        GLES30.glVertexAttribPointer(posLoc, 2, GLES30.GL_FLOAT, false, 16, quadVertices)

        quadVertices.position(2)
        GLES30.glEnableVertexAttribArray(texLoc)
        GLES30.glVertexAttribPointer(texLoc, 2, GLES30.GL_FLOAT, false, 16, quadVertices)

        GLES30.glUniform1i(GLES30.glGetUniformLocation(overlayProgram, "uTransitionType"), transitionType)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(overlayProgram, "uAlpha"), 1f)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(overlayProgram, "uProgress"), progress.coerceIn(0f, 1f))

        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, snapshotTexId)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(overlayProgram, "uTexture"), 0)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, transitionNewTexId)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(overlayProgram, "uNewTexture"), 1)

        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)

        GLES30.glDisableVertexAttribArray(posLoc)
        GLES30.glDisableVertexAttribArray(texLoc)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
    }

    private fun computeCropBackdropMatrix(framing: FramingConfig) {
        val surfaceAspect = surfaceWidth.toFloat() / surfaceHeight.toFloat()
        val swapped = (mediaUnappliedRotation % 180) != 0
        val logicalW = (if (swapped) mediaHeight else mediaWidth).coerceAtLeast(1)
        val logicalH = (if (swapped) mediaWidth else mediaHeight).coerceAtLeast(1)
        val mediaAspect = FramingBoundsMath.effectiveCroppedAspect(framing, logicalW, logicalH)

        // Exact isotropic corner-coverage formula under arbitrary rotation (no black corner triangles)
        val rad = Math.toRadians(framing.rotationDegrees.toDouble())
        val cosA = abs(cos(rad)).toFloat()
        val sinA = abs(sin(rad)).toFloat()
        val reqW = surfaceAspect * cosA + sinA
        val reqH = surfaceAspect * sinA + cosA
        val coverScale = maxOf(reqW / mediaAspect, reqH) * 1.12f

        val halfW = coverScale * mediaAspect
        val halfH = coverScale

        Matrix.orthoM(projMatrix, 0, -surfaceAspect, surfaceAspect, -1f, 1f, -1f, 1f)
        Matrix.setIdentityM(modelMatrix, 0)
        val totalRotation = framing.rotationDegrees + mediaUnappliedRotation.toFloat()
        if (totalRotation != 0f) {
            Matrix.rotateM(modelMatrix, 0, -totalRotation, 0f, 0f, 1f)
        }
        val scaleX = if (swapped) halfH else halfW
        val scaleY = if (swapped) halfW else halfH
        scaleModelMirrored(framing, swapped, scaleX, scaleY)
        Matrix.multiplyMM(mvpMatrix, 0, projMatrix, 0, modelMatrix, 0)
    }

    private fun computeMvpMatrix(framing: FramingConfig) {
        val surfaceAspect = surfaceWidth.toFloat() / surfaceHeight.toFloat()
        val swapped = (mediaUnappliedRotation % 180) != 0
        val logicalW = (if (swapped) mediaHeight else mediaWidth).coerceAtLeast(1)
        val logicalH = (if (swapped) mediaWidth else mediaHeight).coerceAtLeast(1)

        val base = FramingBoundsMath.computeBaseHalfExtents(
            framing = framing,
            surfaceWidth = surfaceWidth,
            surfaceHeight = surfaceHeight,
            logicalMediaWidth = logicalW,
            logicalMediaHeight = logicalH,
        )

        val zoom = framing.zoom.coerceIn(0.25f, 5.0f)
        val clampedFraming = FramingBoundsMath.clampOffsetsIfRestricted(
            framing = framing,
            surfaceWidth = surfaceWidth,
            surfaceHeight = surfaceHeight,
            logicalMediaWidth = logicalW,
            logicalMediaHeight = logicalH,
        )
        val parallaxShiftX = if (clampedFraming.parallaxEnabled) {
            val overflowX = (base.rotatedHalfW * zoom - surfaceAspect).coerceAtLeast(0f)
            (0.5f - parallaxOffset) * 2f * overflowX
        } else {
            0f
        }

        val panX = clampedFraming.offsetX * surfaceAspect + parallaxShiftX
        val panY = clampedFraming.offsetY

        Matrix.orthoM(projMatrix, 0, -surfaceAspect, surfaceAspect, -1f, 1f, -1f, 1f)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, panX, panY, 0f)
        val totalRotation = framing.rotationDegrees + mediaUnappliedRotation.toFloat()
        if (totalRotation != 0f) {
            Matrix.rotateM(modelMatrix, 0, -totalRotation, 0f, 0f, 1f)
        }
        val scaleX = (if (swapped) base.halfH else base.halfW) * zoom
        val scaleY = (if (swapped) base.halfW else base.halfH) * zoom
        lastQuadHalfX = scaleX
        lastQuadHalfY = scaleY
        scaleModelMirrored(framing, swapped, scaleX, scaleY)
        Matrix.multiplyMM(mvpMatrix, 0, projMatrix, 0, modelMatrix, 0)
    }

    /** Scales the quad, mirrored as asked. [axesSwapped]: the raw video frame lies on its side. */
    private fun scaleModelMirrored(framing: FramingConfig, axesSwapped: Boolean, scaleX: Float, scaleY: Float) {
        val flipX = if (axesSwapped) framing.flipVertical else framing.flipHorizontal
        val flipY = if (axesSwapped) framing.flipHorizontal else framing.flipVertical
        Matrix.scaleM(modelMatrix, 0, if (flipX) -scaleX else scaleX, if (flipY) -scaleY else scaleY, 1f)
    }

    private fun createProgram(vertexSrc: String, fragmentSrc: String): Int {
        val vertexShader = compileShader(GLES30.GL_VERTEX_SHADER, vertexSrc)
        val fragmentShader = compileShader(GLES30.GL_FRAGMENT_SHADER, fragmentSrc)
        if (vertexShader == 0 || fragmentShader == 0) return 0

        val program = GLES30.glCreateProgram()
        GLES30.glAttachShader(program, vertexShader)
        GLES30.glAttachShader(program, fragmentShader)
        GLES30.glLinkProgram(program)

        val status = IntArray(1)
        GLES30.glGetProgramiv(program, GLES30.GL_LINK_STATUS, status, 0)
        GLES30.glDeleteShader(vertexShader)
        GLES30.glDeleteShader(fragmentShader)
        if (status[0] == 0) {
            Log.e(tag, "Program link error: ${GLES30.glGetProgramInfoLog(program)}")
            GLES30.glDeleteProgram(program)
            return 0
        }
        return program
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, src)
        GLES30.glCompileShader(shader)
        val status = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            Log.e(tag, "Shader compile error: ${GLES30.glGetShaderInfoLog(shader)}")
            GLES30.glDeleteShader(shader)
            return 0
        }
        return shader
    }

    companion object {
        private const val BLUR_PYRAMID_LEVELS = 5

        /**
         * Share of its own light the backdrop always keeps. Its darkening subtracts a fixed amount, which alone
         * turned the backdrop of dark photos into plain black bars. Light tones never go down to this floor.
         */
        private const val BACKDROP_TONE_FLOOR = 0.7f

        private const val TRANSITION_TYPE_SNAPSHOT_HOLD = -1
        private const val TRANSITION_TYPE_CROSSFADE = 0
        private const val TRANSITION_TYPE_FADE_BLACK = 1
        private const val TRANSITION_TYPE_ZOOM_FADE = 2
        private const val TRANSITION_TYPE_SLIDE = 3

        private val ANIMATED_TRANSITIONS = listOf(
            TransitionMode.CROSSFADE,
            TransitionMode.FADE_BLACK,
            TransitionMode.ZOOM_FADE,
            TransitionMode.SLIDE,
        )

        private const val VERTEX_SHADER = """
            attribute vec4 aPosition;
            attribute vec2 aTexCoord;
            uniform mat4 uMvpMatrix;
            uniform mat4 uTexMatrix;
            uniform vec4 uCropRect;
            varying vec2 vTexCoord;
            varying vec2 vScreenUv;
            varying vec2 vQuadUv;
            void main() {
                gl_Position = uMvpMatrix * aPosition;
                vec2 croppedQuad = vec2(
                    mix(uCropRect.x, uCropRect.z, aTexCoord.x),
                    mix(uCropRect.y, uCropRect.w, aTexCoord.y)
                );
                vTexCoord = (uTexMatrix * vec4(croppedQuad, 0.0, 1.0)).xy;
                vScreenUv = gl_Position.xy * 0.5 + 0.5;
                vQuadUv = aTexCoord;
            }
        """

        // Multi-ring circular Gaussian-weighted blur (zero extra cost when uBlurRadius <= 0.0005)
        private const val SAMPLE_AND_FILTER_BODY = """
            vec4 color;
            if (uBlurRadius > 0.0005) {
                vec2 rad = vec2(uBlurRadius * uBlurAspectX, uBlurRadius);
                vec2 bMin = uTexCropBounds.xy;
                vec2 bMax = uTexCropBounds.zw;
                vec4 acc = texture2D(uTexture, vTexCoord) * 0.16;
                // Inner ring (8 taps, 0.48 * radius)
                for (int i = 0; i < 8; i++) {
                    float a = float(i) * 0.78539816;
                    vec2 off = vec2(cos(a), sin(a)) * rad * 0.48;
                    acc += texture2D(uTexture, clamp(vTexCoord + off, bMin, bMax)) * 0.06;
                }
                // Outer ring (12 taps, 1.0 * radius, phase shifted)
                for (int i = 0; i < 12; i++) {
                    float a = float(i) * 0.52359877 + 0.261799;
                    vec2 off = vec2(cos(a), sin(a)) * rad;
                    acc += texture2D(uTexture, clamp(vTexCoord + off, bMin, bMax)) * 0.03;
                }
                color = acc;
            } else {
                color = texture2D(uTexture, vTexCoord);
            }

            vec3 toneFloor = color.rgb * uToneFloor;
            // Brightness
            color.rgb += uBrightness;
            // Contrast
            color.rgb = (color.rgb - 0.5) * uContrast + 0.5;
            // Saturation
            float luma = dot(color.rgb, vec3(0.2126, 0.7152, 0.0722));
            color.rgb = mix(vec3(luma), color.rgb, uSaturation);
            color.rgb = max(color.rgb, toneFloor);
            // Vignette
            if (uVignette > 0.001) {
                vec2 centered = vScreenUv - vec2(0.5);
                float dist = length(centered) * 1.4142;
                float vig = 1.0 - smoothstep(0.35, 1.15, dist) * uVignette;
                color.rgb *= vig;
            }
            // Progressive isotropic edge feathering (0.0 = opaque, identical to legacy)
            float alpha = 1.0;
            if (uEdgeFeather.x > 0.0001 || uEdgeFeather.y > 0.0001) {
                float fx = (uEdgeFeather.x > 0.0001)
                    ? smoothstep(0.0, uEdgeFeather.x, min(vQuadUv.x, 1.0 - vQuadUv.x))
                    : 1.0;
                float fy = (uEdgeFeather.y > 0.0001)
                    ? smoothstep(0.0, uEdgeFeather.y, min(vQuadUv.y, 1.0 - vQuadUv.y))
                    : 1.0;
                alpha = fx * fy;
            }
            gl_FragColor = vec4(clamp(color.rgb, 0.0, 1.0), alpha);
        """

        private const val PHOTO_FRAGMENT_SHADER = """
            precision mediump float;
            uniform sampler2D uTexture;
            uniform vec4 uTexCropBounds;
            uniform float uBlurRadius;
            uniform float uBlurAspectX;
            uniform float uBrightness;
            uniform float uContrast;
            uniform float uSaturation;
            uniform float uVignette;
            uniform vec2 uEdgeFeather;
            uniform float uToneFloor;
            varying vec2 vTexCoord;
            varying vec2 vScreenUv;
            varying vec2 vQuadUv;
            void main() {
                $SAMPLE_AND_FILTER_BODY
            }
        """

        private const val VIDEO_FRAGMENT_SHADER = """
            #extension GL_OES_EGL_image_external : require
            precision mediump float;
            uniform samplerExternalOES uTexture;
            uniform vec4 uTexCropBounds;
            uniform float uBlurRadius;
            uniform float uBlurAspectX;
            uniform float uBrightness;
            uniform float uContrast;
            uniform float uSaturation;
            uniform float uVignette;
            uniform vec2 uEdgeFeather;
            uniform float uToneFloor;
            varying vec2 vTexCoord;
            varying vec2 vScreenUv;
            varying vec2 vQuadUv;
            void main() {
                $SAMPLE_AND_FILTER_BODY
            }
        """

        private const val OVERLAY_VERTEX_SHADER = """
            attribute vec4 aPosition;
            attribute vec2 aTexCoord;
            varying vec2 vTexCoord;
            void main() {
                gl_Position = aPosition;
                vTexCoord = aTexCoord;
            }
        """

        private const val OVERLAY_FRAGMENT_SHADER = """
            precision mediump float;
            uniform sampler2D uTexture;
            uniform sampler2D uNewTexture;
            uniform float uAlpha;
            uniform float uProgress;
            uniform int uTransitionType;
            varying vec2 vTexCoord;
            void main() {
                if (uTransitionType < 0) {
                    vec4 c = texture2D(uTexture, vTexCoord);
                    gl_FragColor = vec4(c.rgb, uAlpha);
                    return;
                }

                float p = smoothstep(0.0, 1.0, clamp(uProgress, 0.0, 1.0));

                if (uTransitionType == 1) {
                    // FADE_BLACK: 0.0..0.5 old -> #000000, 0.5..1.0 #000000 -> new
                    if (p < 0.5) {
                        vec3 oldCol = texture2D(uTexture, vTexCoord).rgb;
                        gl_FragColor = vec4(oldCol * (1.0 - p * 2.0), 1.0);
                    } else {
                        vec3 newCol = texture2D(uNewTexture, vTexCoord).rgb;
                        gl_FragColor = vec4(newCol * ((p - 0.5) * 2.0), 1.0);
                    }
                } else if (uTransitionType == 2) {
                    // ZOOM_FADE: crossfade with subtle pull-back zoom (1.05 -> 1.00) centered on (0.5, 0.5)
                    float scale = mix(1.05, 1.0, p);
                    vec2 newUv = clamp((vTexCoord - vec2(0.5)) / scale + vec2(0.5), 0.0, 1.0);
                    vec3 oldCol = texture2D(uTexture, vTexCoord).rgb;
                    vec3 newCol = texture2D(uNewTexture, newUv).rgb;
                    gl_FragColor = vec4(mix(oldCol, newCol, p), 1.0);
                } else if (uTransitionType == 3) {
                    // SLIDE: new enters from right while old exits to left with clean UV clamping
                    float splitX = 1.0 - p;
                    if (vTexCoord.x < splitX) {
                        vec2 oldUv = vec2(clamp(vTexCoord.x + p, 0.0, 1.0), vTexCoord.y);
                        gl_FragColor = vec4(texture2D(uTexture, oldUv).rgb, 1.0);
                    } else {
                        vec2 newUv = vec2(clamp(vTexCoord.x - splitX, 0.0, 1.0), vTexCoord.y);
                        gl_FragColor = vec4(texture2D(uNewTexture, newUv).rgb, 1.0);
                    }
                } else {
                    // CROSSFADE
                    vec3 oldCol = texture2D(uTexture, vTexCoord).rgb;
                    vec3 newCol = texture2D(uNewTexture, vTexCoord).rgb;
                    gl_FragColor = vec4(mix(oldCol, newCol, p), 1.0);
                }
            }
        """

        // Dual-Kawase 5-tap downsample kernel
        private const val KAWASE_DOWN_FRAGMENT_SHADER = """
            precision mediump float;
            uniform sampler2D uTexture;
            uniform vec2 uHalfPixel;
            uniform float uOffset;
            varying vec2 vTexCoord;
            void main() {
                vec2 d = uHalfPixel * uOffset;
                vec4 sum = texture2D(uTexture, vTexCoord) * 4.0;
                sum += texture2D(uTexture, vTexCoord - d);
                sum += texture2D(uTexture, vTexCoord + d);
                sum += texture2D(uTexture, vTexCoord + vec2(d.x, -d.y));
                sum += texture2D(uTexture, vTexCoord - vec2(d.x, -d.y));
                gl_FragColor = vec4(sum.rgb * 0.125, 1.0);
            }
        """

        // Dual-Kawase 8-tap upsample kernel
        private const val KAWASE_UP_FRAGMENT_SHADER = """
            precision mediump float;
            uniform sampler2D uTexture;
            uniform vec2 uHalfPixel;
            uniform float uOffset;
            varying vec2 vTexCoord;
            void main() {
                vec2 hp = uHalfPixel * uOffset;
                vec4 sum = texture2D(uTexture, vTexCoord + vec2(-hp.x * 2.0, 0.0));
                sum += texture2D(uTexture, vTexCoord + vec2(-hp.x, hp.y)) * 2.0;
                sum += texture2D(uTexture, vTexCoord + vec2(0.0, hp.y * 2.0));
                sum += texture2D(uTexture, vTexCoord + vec2(hp.x, hp.y)) * 2.0;
                sum += texture2D(uTexture, vTexCoord + vec2(hp.x * 2.0, 0.0));
                sum += texture2D(uTexture, vTexCoord + vec2(hp.x, -hp.y)) * 2.0;
                sum += texture2D(uTexture, vTexCoord + vec2(0.0, -hp.y * 2.0));
                sum += texture2D(uTexture, vTexCoord + vec2(-hp.x, -hp.y)) * 2.0;
                gl_FragColor = vec4(sum.rgb / 12.0, 1.0);
            }
        """

        // Final smooth backdrop upscale + color grading + screen-space vignette
        private const val BACKDROP_COMPOSITE_FRAGMENT_SHADER = """
            precision mediump float;
            uniform sampler2D uTexture;
            uniform vec2 uHalfPixel;
            uniform float uBrightness;
            uniform float uContrast;
            uniform float uSaturation;
            uniform float uVignette;
            uniform float uToneFloor;
            varying vec2 vTexCoord;
            void main() {
                vec2 hp = uHalfPixel;
                vec4 sum = texture2D(uTexture, vTexCoord + vec2(-hp.x * 2.0, 0.0));
                sum += texture2D(uTexture, vTexCoord + vec2(-hp.x, hp.y)) * 2.0;
                sum += texture2D(uTexture, vTexCoord + vec2(0.0, hp.y * 2.0));
                sum += texture2D(uTexture, vTexCoord + vec2(hp.x, hp.y)) * 2.0;
                sum += texture2D(uTexture, vTexCoord + vec2(hp.x * 2.0, 0.0));
                sum += texture2D(uTexture, vTexCoord + vec2(hp.x, -hp.y)) * 2.0;
                sum += texture2D(uTexture, vTexCoord + vec2(0.0, -hp.y * 2.0));
                sum += texture2D(uTexture, vTexCoord + vec2(-hp.x, -hp.y)) * 2.0;
                vec3 rgb = sum.rgb / 12.0;
                vec3 toneFloor = rgb * uToneFloor;

                rgb += uBrightness;
                rgb = (rgb - 0.5) * uContrast + 0.5;
                float luma = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
                rgb = mix(vec3(luma), rgb, uSaturation);
                rgb = max(rgb, toneFloor);
                if (uVignette > 0.001) {
                    vec2 centered = vTexCoord - vec2(0.5);
                    float dist = length(centered) * 1.4142;
                    float vig = 1.0 - smoothstep(0.35, 1.15, dist) * uVignette;
                    rgb *= vig;
                }
                gl_FragColor = vec4(clamp(rgb, 0.0, 1.0), 1.0);
            }
        """
    }
}
