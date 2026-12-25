// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers.ui.framing

import android.graphics.SurfaceTexture
import android.net.Uri
import android.view.Surface
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.ultimatewallpapers.R
import androidx.media3.common.util.UnstableApi
import io.github.ultimatewallpapers.data.db.MediaItemEntity
import io.github.ultimatewallpapers.data.model.EffectiveVisualConfig
import io.github.ultimatewallpapers.data.model.MediaType
import io.github.ultimatewallpapers.wallpaper.gl.PhotoDecoder
import io.github.ultimatewallpapers.wallpaper.gl.SnapFeedback
import io.github.ultimatewallpapers.wallpaper.gl.WallpaperGlRenderer
import io.github.ultimatewallpapers.wallpaper.video.WallpaperVideoPlayer
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs

/**
 * Real-time OpenGL ES 3.0 preview card powered by the exact same WallpaperGlRenderer and shaders
 * as the live wallpaper service, with direct pinch-to-zoom, pan, two-finger rotate gestures,
 * magnetic snap guide lines, and live video frame scrubbing + trimmed loop preview.
 */
@OptIn(UnstableApi::class)
@Composable
fun LiveGlPreviewSurface(
    media: MediaItemEntity?,
    visualConfig: EffectiveVisualConfig,
    parallaxPreviewOffset: Float,
    snapFeedback: SnapFeedback = SnapFeedback(),
    showZoomBadge: Boolean = false,
    scrubVideoPositionMs: Long? = null,
    seekOnResumeMs: Long? = null,
    seekOnResumeNonce: Int = 0,
    onMediaDimensionsReady: (logicalWidth: Int, logicalHeight: Int) -> Unit = { _, _ -> },
    onVideoDurationReady: (durationMs: Long) -> Unit = {},
    onGestureStart: () -> Unit = {},
    onGestureEnd: () -> Unit = {},
    onTransformGesture: (zoomFactor: Float, panDeltaNormX: Float, panDeltaNormY: Float, rotationDeltaDeg: Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val displayMetrics = context.resources.displayMetrics
    val screenAspect = remember(displayMetrics.widthPixels, displayMetrics.heightPixels) {
        (displayMetrics.widthPixels.toFloat() / displayMetrics.heightPixels.coerceAtLeast(1).toFloat())
            .coerceIn(0.35f, 0.85f)
    }

    var surfaceReady by remember { mutableStateOf(false) }
    var boxWidthPx by remember { mutableIntStateOf(1) }
    var boxHeightPx by remember { mutableIntStateOf(1) }
    val latestOnGestureStart by rememberUpdatedState(onGestureStart)
    val latestOnGestureEnd by rememberUpdatedState(onGestureEnd)
    val latestOnTransform by rememberUpdatedState(onTransformGesture)
    val latestOnDims by rememberUpdatedState(onMediaDimensionsReady)
    val latestOnDuration by rememberUpdatedState(onVideoDurationReady)

    val previewHolder = remember {
        var rendererRef: WallpaperGlRenderer? = null
        val videoPlayer = WallpaperVideoPlayer(
            context = appContext,
            onVideoSizeChanged = { w, h, rot ->
                rendererRef?.onVideoSizeChanged(w, h, rot)
                val swapped = (rot % 180) != 0
                latestOnDims(if (swapped) h else w, if (swapped) w else h)
            },
            onVideoFinishedNaturally = {},
            onVideoError = {},
            onDurationKnown = { dur -> latestOnDuration(dur) },
            onRenderedFirstFrame = { rendererRef?.onVideoFirstFrameRendered() },
        )
        val renderer = WallpaperGlRenderer(
            tag = "PreviewGlRenderer",
            onVideoSurfaceReady = { surf -> videoPlayer.attachSurface(surf) },
            onVideoSurfaceDestroyed = { videoPlayer.detachSurface() },
        )
        rendererRef = renderer
        PreviewEngineHolder(renderer = renderer, videoPlayer = videoPlayer)
    }

    DisposableEffect(previewHolder) {
        onDispose {
            previewHolder.videoPlayer.release()
            previewHolder.renderer.release()
            previewHolder.windowSurface?.release()
            previewHolder.windowSurface = null
        }
    }

    LaunchedEffect(media?.id, media?.documentUri, surfaceReady) {
        if (!surfaceReady) return@LaunchedEffect
        if (media == null) {
            previewHolder.videoPlayer.stopAndClear()
            previewHolder.renderer.clearToBackdrop(visualConfig)
            return@LaunchedEffect
        }
        val uri = Uri.parse(media.documentUri)
        when (media.mediaType) {
            MediaType.PHOTO -> {
                previewHolder.videoPlayer.stopAndClear()
                val bitmap = PhotoDecoder.decodeForTexture(
                    context = appContext,
                    uri = uri,
                    surfaceWidth = boxWidthPx.coerceAtLeast(540),
                    surfaceHeight = boxHeightPx.coerceAtLeast(1200),
                )
                if (bitmap != null) {
                    latestOnDims(bitmap.width, bitmap.height)
                    previewHolder.renderer.showPhoto(bitmap, visualConfig)
                } else {
                    previewHolder.renderer.clearToBackdrop(visualConfig)
                }
            }

            MediaType.VIDEO -> {
                // Load unclipped full video in preview so dragging Start/End scrub handles is instant with zero reload flicker
                previewHolder.renderer.prepareForVideo(visualConfig)
                previewHolder.videoPlayer.loadAndPlay(
                    uri = uri,
                    startPositionMs = visualConfig.framing.videoStartMs,
                    shouldPlayImmediately = scrubVideoPositionMs == null,
                )
            }
        }
    }

    // Live scrubbing: pause & seek right to exact frame while dragging Start/End trim handles
    LaunchedEffect(scrubVideoPositionMs, surfaceReady, media?.id) {
        if (!surfaceReady || media?.mediaType != MediaType.VIDEO) return@LaunchedEffect
        if (scrubVideoPositionMs != null) {
            previewHolder.videoPlayer.setPlaying(false)
            previewHolder.videoPlayer.seekTo(scrubVideoPositionMs, exact = true)
        } else {
            previewHolder.videoPlayer.setPlaying(true)
        }
    }

    // Jump to target preview point when user releases a trim handle or taps ±0.5s fine steppers
    LaunchedEffect(seekOnResumeNonce) {
        if (seekOnResumeNonce == 0 || !surfaceReady || media?.mediaType != MediaType.VIDEO) return@LaunchedEffect
        val target = seekOnResumeMs ?: return@LaunchedEffect
        previewHolder.videoPlayer.seekTo(target, exact = true)
        if (scrubVideoPositionMs == null) {
            previewHolder.videoPlayer.setPlaying(true)
        }
    }

    // Live trimmed loop preview: cleanly loops between [videoStartMs .. videoEndMs] while playing
    LaunchedEffect(
        media?.id,
        surfaceReady,
        visualConfig.framing.videoStartMs,
        visualConfig.framing.videoEndMs,
        scrubVideoPositionMs,
    ) {
        if (!surfaceReady || media?.mediaType != MediaType.VIDEO || scrubVideoPositionMs != null) {
            return@LaunchedEffect
        }
        val startMs = visualConfig.framing.videoStartMs.coerceAtLeast(0L)
        val endMs = visualConfig.framing.videoEndMs?.takeIf { it > startMs + 200L }
        if (startMs == 0L && endMs == null) return@LaunchedEffect

        while (true) {
            previewHolder.videoPlayer.queryCurrentPosition { pos ->
                if (pos < startMs - 80L || (endMs != null && pos >= endMs)) {
                    previewHolder.videoPlayer.seekTo(startMs, exact = true)
                }
            }
            delay(65L)
        }
    }

    LaunchedEffect(visualConfig, surfaceReady) {
        if (surfaceReady) {
            previewHolder.renderer.updateVisualConfig(visualConfig)
        }
    }

    LaunchedEffect(parallaxPreviewOffset, surfaceReady) {
        if (surfaceReady) {
            previewHolder.renderer.updateParallaxOffset(parallaxPreviewOffset)
        }
    }

    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier = modifier
            .aspectRatio(screenAspect)
            .clip(shape)
            .border(2.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .onSizeChanged { size ->
                boxWidthPx = size.width.coerceAtLeast(1)
                boxHeightPx = size.height.coerceAtLeast(1)
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    latestOnGestureStart()

                    var zoomCumulative = 1f
                    var rotationCumulative = 0f
                    var panCumulative = Offset.Zero
                    var pastTouchSlop = false
                    var rotationUnlocked = false
                    val touchSlop = viewConfiguration.touchSlop

                    do {
                        val event = awaitPointerEvent()
                        if (event.changes.any { it.isConsumed }) break

                        val pressedCount = event.changes.count { it.pressed }
                        if (pressedCount == 0) break

                        val zoomChange = event.calculateZoom()
                        val rotationChange = event.calculateRotation()
                        val panChange = event.calculatePan()

                        if (!pastTouchSlop) {
                            zoomCumulative *= zoomChange
                            rotationCumulative += rotationChange
                            panCumulative += panChange

                            val centroidSize = event.calculateCentroidSize(useCurrent = false)
                            val zoomMotion = abs(1f - zoomCumulative) * centroidSize
                            val rotMotion = abs(rotationCumulative * PI.toFloat() * centroidSize / 180f)
                            val panMotion = panCumulative.getDistance()

                            // Low threshold for 2-finger pinch so zooming works effortlessly even on compact previews
                            val effectiveSlop = if (pressedCount >= 2) touchSlop * 0.30f else touchSlop * 0.55f
                            if (zoomMotion > effectiveSlop || rotMotion > touchSlop || panMotion > effectiveSlop) {
                                pastTouchSlop = true
                                rotationUnlocked = abs(rotationCumulative) >= 12f
                            }
                        }

                        if (pastTouchSlop) {
                            if (!rotationUnlocked && pressedCount >= 2) {
                                rotationCumulative += rotationChange
                                if (abs(rotationCumulative) >= 12f) {
                                    rotationUnlocked = true
                                }
                            }
                            val effectiveRot = if (rotationUnlocked) rotationChange else 0f
                            val effectiveZoom = if (pressedCount >= 2) zoomChange else 1f
                            if (effectiveZoom != 1f || panChange != Offset.Zero || effectiveRot != 0f) {
                                val normDx = panChange.x / (boxWidthPx / 2f)
                                val normDy = -panChange.y / (boxHeightPx / 2f)
                                latestOnTransform(effectiveZoom, normDx, normDy, effectiveRot)
                            }
                            event.changes.forEach { change ->
                                if (change.positionChanged()) {
                                    change.consume()
                                }
                            }
                        }
                    } while (event.changes.any { it.pressed })

                    latestOnGestureEnd()
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                TextureView(ctx).apply {
                    isOpaque = true
                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        override fun onSurfaceTextureAvailable(
                            st: SurfaceTexture,
                            width: Int,
                            height: Int,
                        ) {
                            previewHolder.windowSurface?.release()
                            val surf = Surface(st)
                            previewHolder.windowSurface = surf
                            previewHolder.renderer.onSurfaceCreated(surf)
                            previewHolder.renderer.onSurfaceChanged(width, height)
                            surfaceReady = true
                        }

                        override fun onSurfaceTextureSizeChanged(
                            st: SurfaceTexture,
                            width: Int,
                            height: Int,
                        ) {
                            previewHolder.renderer.onSurfaceChanged(width, height)
                        }

                        override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                            surfaceReady = false
                            previewHolder.videoPlayer.stopAndClear()
                            previewHolder.renderer.onSurfaceDestroyed()
                            previewHolder.windowSurface?.release()
                            previewHolder.windowSurface = null
                            return true
                        }

                        override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
                    }
                }
            },
        )

        if (snapFeedback.snappedX || snapFeedback.snappedY) {
            val guideColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
            Canvas(modifier = Modifier.fillMaxSize()) {
                if (snapFeedback.snappedX) {
                    val cx = size.width / 2f
                    drawLine(
                        color = guideColor,
                        start = Offset(cx, 0f),
                        end = Offset(cx, size.height),
                        strokeWidth = 2.5f,
                    )
                }
                if (snapFeedback.snappedY) {
                    val cy = size.height / 2f
                    drawLine(
                        color = guideColor,
                        start = Offset(0f, cy),
                        end = Offset(size.width, cy),
                        strokeWidth = 2.5f,
                    )
                }
            }
        }

        if (showZoomBadge && media != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 8.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.Black.copy(alpha = 0.68f))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
                Text(
                    text = String.format(Locale.US, "%.2f×", visualConfig.framing.zoom),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                )
            }
        }

        if (media == null) {
            Text(
                text = stringResource(R.string.framing_preview_empty),
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.7f),
            )
        }
    }
}

@OptIn(UnstableApi::class)
private class PreviewEngineHolder(
    val renderer: WallpaperGlRenderer,
    val videoPlayer: WallpaperVideoPlayer,
    var windowSurface: Surface? = null,
)
