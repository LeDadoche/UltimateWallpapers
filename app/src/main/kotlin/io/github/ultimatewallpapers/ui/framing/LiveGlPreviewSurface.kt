// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers.ui.framing

import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.net.Uri
import android.os.SystemClock
import android.view.Surface
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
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
import kotlin.math.roundToInt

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
    gesturesEnabled: Boolean = true,
    enforceScreenAspect: Boolean = true,
    scrubVideoPositionMs: Long? = null,
    seekOnResumeMs: Long? = null,
    seekOnResumeNonce: Int = 0,
    onMediaDimensionsReady: (logicalWidth: Int, logicalHeight: Int) -> Unit = { _, _ -> },
    onVideoDurationReady: (durationMs: Long) -> Unit = {},
    onGestureStart: () -> Unit = {},
    onGestureEnd: () -> Unit = {},
    onTransformGesture: (zoomFactor: Float, panDeltaNormX: Float, panDeltaNormY: Float, rotationDeltaDeg: Float) -> Unit,
    eyedropperActive: Boolean = false,
    onEyedropperColorSampled: (argb: Long, isFinal: Boolean) -> Unit = { _, _ -> },
    overlayContent: (@Composable BoxScope.() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val density = LocalDensity.current
    val displayMetrics = context.resources.displayMetrics
    val screenAspect = remember(displayMetrics.widthPixels, displayMetrics.heightPixels) {
        (displayMetrics.widthPixels.toFloat() / displayMetrics.heightPixels.coerceAtLeast(1).toFloat())
            .coerceIn(0.35f, 0.85f)
    }

    var surfaceReady by remember { mutableStateOf(false) }
    // Media whose own settings the renderer may use: until its picture is ready, the previous one stays untouched
    var loadedMediaId by remember { mutableStateOf<Long?>(null) }
    var textureViewRef by remember { mutableStateOf<TextureView?>(null) }
    var boxWidthPx by remember { mutableIntStateOf(1) }
    var boxHeightPx by remember { mutableIntStateOf(1) }
    var eyedropperTouchPos by remember { mutableStateOf<Offset?>(null) }
    var eyedropperSampledArgb by remember { mutableStateOf<Long?>(null) }
    var eyedropperPillW by remember { mutableIntStateOf(0) }
    var eyedropperPillH by remember { mutableIntStateOf(0) }
    val eyedropperBitmapHolder = remember { EyedropperBitmapHolder() }

    val latestOnGestureStart by rememberUpdatedState(onGestureStart)
    val latestOnGestureEnd by rememberUpdatedState(onGestureEnd)
    val latestOnTransform by rememberUpdatedState(onTransformGesture)
    val latestOnDims by rememberUpdatedState(onMediaDimensionsReady)
    val latestOnDuration by rememberUpdatedState(onVideoDurationReady)
    val latestOnEyedropperSampled by rememberUpdatedState(onEyedropperColorSampled)

    val isEyedropperMode = eyedropperActive && media != null

    DisposableEffect(eyedropperBitmapHolder) {
        onDispose {
            eyedropperBitmapHolder.recycle()
        }
    }

    LaunchedEffect(isEyedropperMode, media?.id) {
        if (!isEyedropperMode) {
            eyedropperTouchPos = null
            eyedropperSampledArgb = null
            eyedropperBitmapHolder.recycle()
        }
    }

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
            loadedMediaId = null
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
                loadedMediaId = media.id
            }

            MediaType.VIDEO -> {
                // Load unclipped full video in preview so dragging Start/End scrub handles is instant with zero reload flicker
                previewHolder.renderer.prepareForVideo(visualConfig)
                loadedMediaId = media.id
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

    LaunchedEffect(visualConfig, surfaceReady, loadedMediaId) {
        if (surfaceReady && loadedMediaId == media?.id) {
            previewHolder.renderer.updateVisualConfig(visualConfig)
        }
    }

    LaunchedEffect(parallaxPreviewOffset, surfaceReady) {
        if (surfaceReady) {
            previewHolder.renderer.updateParallaxOffset(parallaxPreviewOffset)
        }
    }

    val shape = RoundedCornerShape(if (enforceScreenAspect) 22.dp else 6.dp)
    val gestureModifier = if (isEyedropperMode) {
        val currentMedia = media
        Modifier.pointerInput(eyedropperActive, currentMedia.id) {
            fun captureSampleBitmap(): Bitmap? {
                val tv = textureViewRef ?: return null
                if (!tv.isAvailable || tv.width <= 0 || tv.height <= 0) return null
                val sampleW = tv.width.coerceAtMost(360).coerceAtLeast(1)
                val sampleH = (tv.height.toFloat() * sampleW / tv.width.toFloat())
                    .roundToInt()
                    .coerceAtLeast(1)
                val existing = eyedropperBitmapHolder.bitmap
                val target = if (
                    existing != null &&
                    !existing.isRecycled &&
                    existing.width == sampleW &&
                    existing.height == sampleH
                ) {
                    existing
                } else {
                    eyedropperBitmapHolder.recycle()
                    Bitmap.createBitmap(sampleW, sampleH, Bitmap.Config.ARGB_8888).also {
                        eyedropperBitmapHolder.bitmap = it
                    }
                }
                return tv.getBitmap(target)
            }

            fun sampleArgbAt(bmp: Bitmap, pos: Offset): Long {
                val normX = (pos.x / boxWidthPx.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                val normY = (pos.y / boxHeightPx.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                val px = (normX * (bmp.width - 1)).roundToInt().coerceIn(0, bmp.width - 1)
                val py = (normY * (bmp.height - 1)).roundToInt().coerceIn(0, bmp.height - 1)
                val pixel = bmp.getPixel(px, py)
                return 0xFF000000L or (pixel.toLong() and 0xFFFFFFL)
            }

            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                down.consume()

                val isVideo = currentMedia.mediaType == MediaType.VIDEO
                var activeBitmap = captureSampleBitmap()
                var lastCaptureTimeMs = SystemClock.uptimeMillis()
                var lastSampled: Long? = null

                fun updateSample(rawPos: Offset) {
                    val clampedPos = Offset(
                        x = rawPos.x.coerceIn(0f, boxWidthPx.coerceAtLeast(1).toFloat()),
                        y = rawPos.y.coerceIn(0f, boxHeightPx.coerceAtLeast(1).toFloat()),
                    )
                    eyedropperTouchPos = clampedPos
                    if (isVideo) {
                        val now = SystemClock.uptimeMillis()
                        if (activeBitmap == null || now - lastCaptureTimeMs >= 90L) {
                            activeBitmap = captureSampleBitmap()
                            lastCaptureTimeMs = now
                        }
                    } else if (activeBitmap == null) {
                        activeBitmap = captureSampleBitmap()
                    }
                    val bmp = activeBitmap ?: return
                    val argb = sampleArgbAt(bmp, clampedPos)
                    lastSampled = argb
                    eyedropperSampledArgb = argb
                    latestOnEyedropperSampled(argb, false)
                }

                updateSample(down.position)
                val pointerId = down.id
                try {
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                        if (!change.pressed) {
                            change.consume()
                            break
                        }
                        if (change.positionChanged()) {
                            change.consume()
                            updateSample(change.position)
                        }
                    }
                } finally {
                    eyedropperTouchPos = null
                    eyedropperSampledArgb = null
                    lastSampled?.let { finalArgb ->
                        latestOnEyedropperSampled(finalArgb, true)
                    }
                }
            }
        }
    } else if (gesturesEnabled) {
        Modifier.pointerInput(Unit) {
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
        }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .then(if (enforceScreenAspect) Modifier.aspectRatio(screenAspect) else Modifier)
            .clip(shape)
            .border(
                width = if (isEyedropperMode || enforceScreenAspect) 2.dp else 1.dp,
                color = if (isEyedropperMode && eyedropperTouchPos == null) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                },
                shape = shape,
            )
            .onSizeChanged { size ->
                boxWidthPx = size.width.coerceAtLeast(1)
                boxHeightPx = size.height.coerceAtLeast(1)
            }
            .then(gestureModifier),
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
                }.also { textureViewRef = it }
            },
        )

        overlayContent?.invoke(this)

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

        if (isEyedropperMode) {
            val touchPos = eyedropperTouchPos
            val sampledArgb = eyedropperSampledArgb
            if (touchPos != null && sampledArgb != null) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val reticleRadius = 11.dp.toPx()
                    drawCircle(
                        color = Color.Black.copy(alpha = 0.65f),
                        radius = reticleRadius,
                        center = touchPos,
                        style = Stroke(width = 3.5.dp.toPx()),
                    )
                    drawCircle(
                        color = Color.White,
                        radius = reticleRadius,
                        center = touchPos,
                        style = Stroke(width = 1.8.dp.toPx()),
                    )
                    drawCircle(
                        color = Color(sampledArgb),
                        radius = 3.dp.toPx(),
                        center = touchPos,
                    )
                }

                val marginPx = with(density) { 8.dp.toPx() }
                val verticalGapPx = with(density) { 32.dp.toPx() }
                val maxPillX = (boxWidthPx - eyedropperPillW - marginPx).coerceAtLeast(marginPx)
                val pillX = (touchPos.x - eyedropperPillW / 2f).coerceIn(marginPx, maxPillX)
                val aboveY = touchPos.y - verticalGapPx - eyedropperPillH
                val maxPillY = (boxHeightPx - eyedropperPillH - marginPx).coerceAtLeast(marginPx)
                val pillY = if (aboveY >= marginPx) {
                    aboveY
                } else {
                    (touchPos.y + verticalGapPx).coerceIn(marginPx, maxPillY)
                }
                val hexText = String.format(Locale.US, "#%06X", sampledArgb and 0xFFFFFFL)

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.95f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset { IntOffset(pillX.roundToInt(), pillY.roundToInt()) }
                        .onSizeChanged { sz ->
                            eyedropperPillW = sz.width
                            eyedropperPillH = sz.height
                        },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(Color(sampledArgb))
                                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                        )
                        Text(
                            text = hexText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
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

private class EyedropperBitmapHolder(
    var bitmap: Bitmap? = null,
) {
    fun recycle() {
        bitmap?.let { if (!it.isRecycled) it.recycle() }
        bitmap = null
    }
}

@OptIn(UnstableApi::class)
private class PreviewEngineHolder(
    val renderer: WallpaperGlRenderer,
    val videoPlayer: WallpaperVideoPlayer,
    var windowSurface: Surface? = null,
)
