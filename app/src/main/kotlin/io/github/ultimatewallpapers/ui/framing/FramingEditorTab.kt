// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers.ui.framing

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoAwesomeMotion
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.ultimatewallpapers.R
import io.github.ultimatewallpapers.data.db.MediaItemEntity
import io.github.ultimatewallpapers.data.model.AppSettings
import io.github.ultimatewallpapers.data.model.BackdropMode
import io.github.ultimatewallpapers.data.model.ConfigOrigin
import io.github.ultimatewallpapers.data.model.EffectiveVisualConfig
import io.github.ultimatewallpapers.data.model.FilterConfig
import io.github.ultimatewallpapers.data.model.FitMode
import io.github.ultimatewallpapers.data.model.FramingConfig
import io.github.ultimatewallpapers.data.model.MediaType
import io.github.ultimatewallpapers.data.model.TransitionMode
import io.github.ultimatewallpapers.wallpaper.gl.FramingBoundsMath
import io.github.ultimatewallpapers.wallpaper.gl.SnapFeedback
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

private val BACKDROP_PALETTE = listOf(
    0xFF000000L to R.string.backdrop_color_oled_black,
    0xFF121212L to R.string.backdrop_color_charcoal,
    0xFF2B2B2BL to R.string.backdrop_color_gray,
    0xFFFFFFFFL to R.string.backdrop_color_white,
    0xFF0B132BL to R.string.backdrop_color_midnight_blue,
    0xFF0D2818L to R.string.backdrop_color_forest,
    0xFF2B0B14L to R.string.backdrop_color_burgundy,
    0xFF261808L to R.string.backdrop_color_amber,
)

private enum class PreviewSize(val labelRes: Int, val pinnedHeightDp: Int, val pipHeightDp: Int) {
    SMALL(R.string.framing_preview_size_s, 150, 155),
    MEDIUM(R.string.framing_preview_size_m, 225, 215),
    LARGE(R.string.framing_preview_size_l, 310, 275),
}

private enum class SaveButtonState {
    DEFAULT,
    MODIFIED,
    CONFIRMED,
}

private enum class CropEdge(val labelRes: Int) {
    TOP(R.string.crop_edge_top),
    BOTTOM(R.string.crop_edge_bottom),
    LEFT(R.string.crop_edge_left),
    RIGHT(R.string.crop_edge_right),
}

private enum class CropHandle {
    TOP_LEFT,
    TOP_RIGHT,
    BOTTOM_LEFT,
    BOTTOM_RIGHT,
    TOP,
    BOTTOM,
    LEFT,
    RIGHT,
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FramingEditorTab(
    albumName: String,
    albumMedia: List<MediaItemEntity>,
    editingMedia: MediaItemEntity?,
    liveMediaId: Long?,
    draftConfig: EffectiveVisualConfig,
    hasUnsavedDraftChanges: Boolean,
    undoCount: Int,
    redoCount: Int,
    settings: AppSettings,
    isSnackbarVisible: Boolean = false,
    onSelectMediaToEdit: (MediaItemEntity) -> Unit,
    onSelectCurrentLiveMedia: () -> Unit,
    onUpdateDraftFraming: (FramingConfig, Boolean) -> Unit,
    onUpdateDraftFilters: (FilterConfig, Boolean) -> Unit,
    onUndoLastEdit: () -> Unit,
    onRedoLastEdit: () -> Unit,
    onTransitionModeSelected: (TransitionMode) -> Unit,
    onTransitionDurationChanged: (Int) -> Unit,
    onSaveForMedia: () -> Unit,
    onStartFromThisWallpaper: () -> Unit,
    onResetMediaOverride: () -> Unit,
    onApplyToAlbum: (clearIndividualOverrides: Boolean) -> Unit,
    onSaveGlobalDefault: () -> Unit,
    onToggleFavorite: (Long) -> Unit = {},
) {
    val context = LocalContext.current
    val view = LocalView.current
    val performConfirmHaptic = {
        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
    }
    val displayMetrics = context.resources.displayMetrics
    val surfaceW = displayMetrics.widthPixels.coerceAtLeast(1)
    val surfaceH = displayMetrics.heightPixels.coerceAtLeast(1)

    var isSaveConfirmed by remember(editingMedia?.id) { mutableStateOf(false) }
    var saveConfirmNonce by remember(editingMedia?.id) { mutableIntStateOf(0) }

    LaunchedEffect(saveConfirmNonce) {
        if (saveConfirmNonce > 0) {
            isSaveConfirmed = true
            delay(1_800L)
            isSaveConfirmed = false
        }
    }

    val saveContainerColor by animateColorAsState(
        targetValue = if (isSaveConfirmed) {
            MaterialTheme.colorScheme.tertiary
        } else {
            MaterialTheme.colorScheme.primary
        },
        label = "saveButtonContainerColor",
    )
    val saveContentColor by animateColorAsState(
        targetValue = if (isSaveConfirmed) {
            MaterialTheme.colorScheme.onTertiary
        } else {
            MaterialTheme.colorScheme.onPrimary
        },
        label = "saveButtonContentColor",
    )
    val floatingSaveBottomPadding by animateDpAsState(
        targetValue = if (isSnackbarVisible) 80.dp else 16.dp,
        label = "floatingSaveBottomPadding",
    )
    val triggerSaveForMedia = {
        performConfirmHaptic()
        saveConfirmNonce++
        onSaveForMedia()
    }

    var scrollViewportBounds by remember { mutableStateOf<Rect?>(null) }
    var saveButtonBounds by remember { mutableStateOf<Rect?>(null) }
    val isBottomSaveVisible = remember(scrollViewportBounds, saveButtonBounds) {
        val viewport = scrollViewportBounds
        val button = saveButtonBounds
        if (viewport == null || button == null) {
            true
        } else {
            button.top < viewport.bottom - 24f && button.bottom > viewport.top
        }
    }

    var subTab by rememberSaveable { mutableIntStateOf(0) }
    var cropPreviewWithEffects by rememberSaveable { mutableStateOf(false) }
    var selectedCropEdgeName by rememberSaveable { mutableStateOf(CropEdge.TOP.name) }
    val selectedCropEdge = remember(selectedCropEdgeName) {
        CropEdge.entries.firstOrNull { it.name == selectedCropEdgeName } ?: CropEdge.TOP
    }
    var previewSizeIndex by rememberSaveable { mutableIntStateOf(1) } // Default: Medium
    var isFloatingPip by rememberSaveable { mutableStateOf(false) }
    var isFullscreenPreview by rememberSaveable { mutableStateOf(false) }
    var parallaxTestOffset by remember { mutableFloatStateOf(0.5f) }
    var showMediaPicker by remember { mutableStateOf(false) }
    var showApplyAlbumDialog by remember { mutableStateOf(false) }
    var isEyedropperActive by remember(editingMedia?.id) { mutableStateOf(false) }

    BackHandler(enabled = isFullscreenPreview) {
        isFullscreenPreview = false
    }

    var mediaLogicalW by remember(editingMedia?.id) { mutableIntStateOf(surfaceW) }
    var mediaLogicalH by remember(editingMedia?.id) { mutableIntStateOf(surfaceH) }
    var videoDurationMs by remember(editingMedia?.id) { mutableLongStateOf(0L) }
    var scrubVideoPositionMs by remember(editingMedia?.id) { mutableStateOf<Long?>(null) }
    var seekOnResumeMs by remember(editingMedia?.id) { mutableStateOf<Long?>(null) }
    var seekOnResumeNonce by remember(editingMedia?.id) { mutableIntStateOf(0) }
    var snapFeedback by remember { mutableStateOf(SnapFeedback()) }
    var snapPulseCounter by remember { mutableIntStateOf(0) }

    // Auto-fade center guide crosshairs shortly after alignment interaction stops
    LaunchedEffect(snapPulseCounter) {
        if (snapFeedback.snappedX || snapFeedback.snappedY || snapFeedback.snappedRotation) {
            delay(550L)
            snapFeedback = SnapFeedback()
        }
    }

    val previewSize = PreviewSize.entries[previewSizeIndex.coerceIn(0, PreviewSize.entries.lastIndex)]
    val framing = draftConfig.framing
    val filters = draftConfig.filters

    LaunchedEffect(subTab, framing.backdropMode) {
        if (subTab != 2 || framing.backdropMode != BackdropMode.SOLID_COLOR) {
            isEyedropperActive = false
        }
    }

    val onEyedropperColorSampled: (Long, Boolean) -> Unit = { argb, isFinal ->
        onUpdateDraftFraming(
            framing.copy(
                backdropMode = BackdropMode.SOLID_COLOR,
                backdropColorArgb = argb,
            ),
            !isFinal,
        )
        if (isFinal) {
            performConfirmHaptic()
            isEyedropperActive = false
        }
    }

    // Draggable PiP coordinates
    var containerWidthPx by remember { mutableIntStateOf(1080) }
    var containerHeightPx by remember { mutableIntStateOf(1800) }
    var pipWidthPx by remember { mutableIntStateOf(260) }
    var pipHeightPx by remember { mutableIntStateOf(520) }
    var pipOffsetX by remember { mutableFloatStateOf(-1f) }
    var pipOffsetY by remember { mutableFloatStateOf(16f) }
    val density = LocalDensity.current

    // Unsnapped continuous accumulators for active touch gestures so magnetic snap never traps
    // zoom (1.0x), center (0,0), or cardinal angles (0/90/180 deg) at 60/120 Hz.
    var gestureRawZoom by remember { mutableFloatStateOf(1f) }
    var gestureRawOffsetX by remember { mutableFloatStateOf(0f) }
    var gestureRawOffsetY by remember { mutableFloatStateOf(0f) }
    var gestureRawRotation by remember { mutableFloatStateOf(0f) }
    var gestureZoomMoved by remember { mutableStateOf(false) }
    var gesturePanMoved by remember { mutableStateOf(false) }
    var gestureRotMoved by remember { mutableStateOf(false) }
    var isGestureZooming by remember { mutableStateOf(false) }

    fun applyFramingWithBounds(candidate: FramingConfig, isContinuous: Boolean) {
        val clamped = FramingBoundsMath.clampOffsetsIfRestricted(
            framing = candidate,
            surfaceWidth = surfaceW,
            surfaceHeight = surfaceH,
            logicalMediaWidth = mediaLogicalW,
            logicalMediaHeight = mediaLogicalH,
        )
        onUpdateDraftFraming(clamped, isContinuous)
    }

    val onPreviewGestureStart: () -> Unit = {
        gestureRawZoom = framing.zoom
        gestureRawOffsetX = framing.offsetX
        gestureRawOffsetY = framing.offsetY
        gestureRawRotation = framing.rotationDegrees
        gestureZoomMoved = false
        gesturePanMoved = false
        gestureRotMoved = false
        isGestureZooming = false
    }

    val onPreviewGestureEnd: () -> Unit = {
        isGestureZooming = false
    }

    val onTransformGesture: (Float, Float, Float, Float) -> Unit = { zoomFactor, dx, dy, rotDelta ->
        if (zoomFactor != 1f) {
            gestureZoomMoved = true
            isGestureZooming = true
            gestureRawZoom = (gestureRawZoom * zoomFactor).coerceIn(0.25f, 5.0f)
        }
        if (dx != 0f || dy != 0f) {
            gesturePanMoved = true
            gestureRawOffsetX = (gestureRawOffsetX + dx).coerceIn(-3.0f, 3.0f)
            gestureRawOffsetY = (gestureRawOffsetY + dy).coerceIn(-3.0f, 3.0f)
        }
        if (rotDelta != 0f) {
            gestureRotMoved = true
            gestureRawRotation = ((gestureRawRotation + rotDelta + 180f) % 360f + 360f) % 360f - 180f
        }

        val snappedZoom = if (gestureZoomMoved) FramingBoundsMath.snapZoom(gestureRawZoom) else gestureRawZoom
        val (snappedX, didSnapX) = if (gesturePanMoved) FramingBoundsMath.snapOffsetX(gestureRawOffsetX) else (gestureRawOffsetX to false)
        val (snappedY, didSnapY) = if (gesturePanMoved) FramingBoundsMath.snapOffsetY(gestureRawOffsetY) else (gestureRawOffsetY to false)
        val (snappedRot, didSnapRot) = if (gestureRotMoved) {
            FramingBoundsMath.snapRotation(gestureRawRotation)
        } else {
            gestureRawRotation to false
        }

        if (didSnapX || didSnapY || didSnapRot) {
            snapFeedback = SnapFeedback(
                snappedX = didSnapX,
                snappedY = didSnapY,
                snappedRotation = didSnapRot,
            )
            snapPulseCounter++
        } else if (snapFeedback.snappedX || snapFeedback.snappedY) {
            snapFeedback = SnapFeedback()
        }

        val nextFitAfterRot = if (gestureRotMoved &&
            kotlin.math.abs(framing.rotationDegrees) < 0.01f &&
            kotlin.math.abs(snappedRot) > 0.01f
        ) {
            true
        } else {
            framing.fitAfterRotation
        }

        val candidate = framing.copy(
            zoom = snappedZoom,
            offsetX = snappedX,
            offsetY = snappedY,
            rotationDegrees = snappedRot,
            fitAfterRotation = nextFitAfterRot,
        )
        val clamped = FramingBoundsMath.clampOffsetsIfRestricted(
            framing = candidate,
            surfaceWidth = surfaceW,
            surfaceHeight = surfaceH,
            logicalMediaWidth = mediaLogicalW,
            logicalMediaHeight = mediaLogicalH,
        )
        if (clamped.constrainToBounds) {
            gestureRawOffsetX = clamped.offsetX
            gestureRawOffsetY = clamped.offsetY
        }
        onUpdateDraftFraming(clamped, true)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { sz ->
                containerWidthPx = sz.width.coerceAtLeast(1)
                containerHeightPx = sz.height.coerceAtLeast(1)
                if (pipOffsetX < 0f) {
                    val marginPx = with(density) { 12.dp.toPx() }
                    pipOffsetX = (containerWidthPx - pipWidthPx - marginPx).coerceAtLeast(marginPx)
                    pipOffsetY = marginPx
                }
            },
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (subTab == 1) {
                val sanitizedCrop = FramingBoundsMath.sanitizeCrop(framing)
                val neutralCropConfig = remember(framing.videoStartMs, framing.videoEndMs) {
                    EffectiveVisualConfig(
                        framing = FramingConfig(
                            fitMode = FitMode.FIT,
                            zoom = 1.0f,
                            offsetX = 0.0f,
                            offsetY = 0.0f,
                            rotationDegrees = 0.0f,
                            fitAfterRotation = false,
                            constrainToBounds = false,
                            parallaxEnabled = false,
                            backdropMode = BackdropMode.SOLID_COLOR,
                            backdropColorArgb = 0xFF000000L,
                            edgeFeatherStrength = 0.0f,
                            videoStartMs = framing.videoStartMs,
                            videoEndMs = framing.videoEndMs,
                            cropLeft = 0.0f,
                            cropTop = 0.0f,
                            cropRight = 0.0f,
                            cropBottom = 0.0f,
                        ),
                        filters = FilterConfig(),
                    )
                }

                // Compact header: 5 sub-tabs + media picker + Undo/Redo + Reset crop + Preview with effects toggle
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        CustomizeSubTabsRow(
                            subTab = subTab,
                            onSelectSubTab = { subTab = it },
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = editingMedia?.displayName ?: stringResource(R.string.framing_no_media_selected),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (editingMedia != null) {
                                FavoriteStarIconButton(
                                    isFavorite = editingMedia.isFavorite,
                                    onClick = { onToggleFavorite(editingMedia.id) },
                                )
                            }
                            FilledTonalButton(
                                onClick = { showMediaPicker = true },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Icon(Icons.Default.Collections, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(stringResource(R.string.framing_action_choose), maxLines = 1, softWrap = false)
                            }
                        }
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            item {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    FilledTonalIconButton(
                                        onClick = onUndoLastEdit,
                                        enabled = undoCount > 0,
                                        modifier = Modifier.size(34.dp),
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.Undo,
                                            contentDescription = stringResource(R.string.action_undo),
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    FilledTonalIconButton(
                                        onClick = onRedoLastEdit,
                                        enabled = redoCount > 0,
                                        modifier = Modifier.size(34.dp),
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.Redo,
                                            contentDescription = stringResource(R.string.action_redo),
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                            item {
                                FilterChip(
                                    selected = cropPreviewWithEffects,
                                    onClick = { cropPreviewWithEffects = !cropPreviewWithEffects },
                                    label = {
                                        Text(
                                            stringResource(R.string.crop_preview_with_effects),
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            if (cropPreviewWithEffects) Icons.Default.Check else Icons.Default.AutoAwesome,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp),
                                        )
                                    },
                                )
                            }
                            item {
                                AssistChip(
                                    onClick = {
                                        performConfirmHaptic()
                                        applyFramingWithBounds(
                                            framing.copy(
                                                cropLeft = 0f,
                                                cropTop = 0f,
                                                cropRight = 0f,
                                                cropBottom = 0f,
                                            ),
                                            false,
                                        )
                                    },
                                    enabled = sanitizedCrop.hasCrop,
                                    label = {
                                        Text(
                                            stringResource(R.string.crop_action_reset),
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(15.dp))
                                    },
                                )
                            }
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

                // Maximized central crop preview
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(Color.Black)
                        .padding(10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    LiveGlPreviewSurface(
                        media = editingMedia,
                        visualConfig = if (cropPreviewWithEffects) draftConfig else neutralCropConfig,
                        parallaxPreviewOffset = parallaxTestOffset,
                        snapFeedback = if (cropPreviewWithEffects) snapFeedback else SnapFeedback(),
                        showZoomBadge = cropPreviewWithEffects && isGestureZooming,
                        gesturesEnabled = cropPreviewWithEffects,
                        enforceScreenAspect = cropPreviewWithEffects,
                        scrubVideoPositionMs = scrubVideoPositionMs,
                        seekOnResumeMs = seekOnResumeMs,
                        seekOnResumeNonce = seekOnResumeNonce,
                        onMediaDimensionsReady = { w, h ->
                            mediaLogicalW = w
                            mediaLogicalH = h
                        },
                        onVideoDurationReady = { dur ->
                            videoDurationMs = dur
                        },
                        onGestureStart = onPreviewGestureStart,
                        onGestureEnd = onPreviewGestureEnd,
                        onTransformGesture = onTransformGesture,
                        overlayContent = if (!cropPreviewWithEffects && editingMedia != null) {
                            {
                                InteractiveCropOverlay(
                                    framing = framing,
                                    mediaLogicalW = mediaLogicalW,
                                    mediaLogicalH = mediaLogicalH,
                                    onActiveEdgeChanged = { edge -> selectedCropEdgeName = edge.name },
                                    onCropChange = { updated, isContinuous ->
                                        applyFramingWithBounds(updated, isContinuous)
                                    },
                                )
                            }
                        } else {
                            null
                        },
                        modifier = if (cropPreviewWithEffects) Modifier.fillMaxHeight() else Modifier.fillMaxSize(),
                    )
                }

                // Slim bottom edge-selector, ±1% fine slider, and compact Save button
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    val activeValue = when (selectedCropEdge) {
                        CropEdge.TOP -> sanitizedCrop.top
                        CropEdge.BOTTOM -> sanitizedCrop.bottom
                        CropEdge.LEFT -> sanitizedCrop.left
                        CropEdge.RIGHT -> sanitizedCrop.right
                    }
                    val maxForActive = when (selectedCropEdge) {
                        CropEdge.TOP -> (FramingBoundsMath.MAX_CROP_MARGIN - sanitizedCrop.bottom).coerceAtLeast(0f)
                        CropEdge.BOTTOM -> (FramingBoundsMath.MAX_CROP_MARGIN - sanitizedCrop.top).coerceAtLeast(0f)
                        CropEdge.LEFT -> (FramingBoundsMath.MAX_CROP_MARGIN - sanitizedCrop.right).coerceAtLeast(0f)
                        CropEdge.RIGHT -> (FramingBoundsMath.MAX_CROP_MARGIN - sanitizedCrop.left).coerceAtLeast(0f)
                    }
                    val activePercent = (activeValue * 100f).roundToInt()
                    val activeEdgeLabel = stringResource(selectedCropEdge.labelRes)
                    fun updateActiveEdge(newValue: Float, isContinuous: Boolean) {
                        val clamped = newValue.coerceIn(0f, maxForActive)
                        val updated = when (selectedCropEdge) {
                            CropEdge.TOP -> framing.copy(cropTop = clamped)
                            CropEdge.BOTTOM -> framing.copy(cropBottom = clamped)
                            CropEdge.LEFT -> framing.copy(cropLeft = clamped)
                            CropEdge.RIGHT -> framing.copy(cropRight = clamped)
                        }
                        applyFramingWithBounds(updated, isContinuous)
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CropEdge.entries.forEach { edge ->
                                item(key = edge.name) {
                                    val edgeVal = when (edge) {
                                        CropEdge.TOP -> sanitizedCrop.top
                                        CropEdge.BOTTOM -> sanitizedCrop.bottom
                                        CropEdge.LEFT -> sanitizedCrop.left
                                        CropEdge.RIGHT -> sanitizedCrop.right
                                    }
                                    val edgePct = (edgeVal * 100f).roundToInt()
                                    val isSelected = selectedCropEdge == edge
                                    val label = if (isSelected || edgePct > 0) {
                                        stringResource(R.string.crop_edge_value, stringResource(edge.labelRes), edgePct)
                                    } else {
                                        stringResource(edge.labelRes)
                                    }
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = { selectedCropEdgeName = edge.name },
                                        label = { Text(label, maxLines = 1, softWrap = false) },
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            FilledTonalIconButton(
                                onClick = {
                                    val stepped = (((activeValue * 100f).roundToInt() - 1) / 100f).coerceIn(0f, maxForActive)
                                    updateActiveEdge(stepped, false)
                                },
                                enabled = editingMedia != null && activeValue > 0.001f,
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(
                                    Icons.Default.Remove,
                                    contentDescription = stringResource(R.string.cd_crop_decrease, activeEdgeLabel),
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            Slider(
                                value = activeValue.coerceIn(0f, maxForActive.coerceAtLeast(0.01f)),
                                onValueChange = { raw -> updateActiveEdge(raw, true) },
                                valueRange = 0f..maxForActive.coerceAtLeast(0.01f),
                                enabled = editingMedia != null && maxForActive > 0.001f,
                                modifier = Modifier.weight(1f),
                            )
                            FilledTonalIconButton(
                                onClick = {
                                    val stepped = (((activeValue * 100f).roundToInt() + 1) / 100f).coerceIn(0f, maxForActive)
                                    updateActiveEdge(stepped, false)
                                },
                                enabled = editingMedia != null && activeValue < maxForActive - 0.001f,
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(
                                    Icons.Default.Add,
                                    contentDescription = stringResource(R.string.cd_crop_increase, activeEdgeLabel),
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            Text(
                                text = stringResource(R.string.format_percent, activePercent),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.crop_drag_hint),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Button(
                                onClick = triggerSaveForMedia,
                                enabled = editingMedia != null,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = saveContainerColor,
                                    contentColor = saveContentColor,
                                ),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            ) {
                                Icon(
                                    imageVector = if (isSaveConfirmed) Icons.Default.Check else Icons.Default.Save,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(
                                        if (isSaveConfirmed) R.string.framing_save_confirmed else R.string.action_save,
                                    ),
                                    maxLines = 1,
                                    softWrap = false,
                                )
                                if (hasUnsavedDraftChanges && !isSaveConfirmed) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.tertiaryContainer),
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
            // Pinned Preview Panel (stays visible while scrolling controls underneath!)
            if (!isFloatingPip) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = editingMedia?.displayName ?: stringResource(R.string.framing_no_media_selected),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val originLabel = when (draftConfig.framingOrigin) {
                                    ConfigOrigin.MEDIA -> stringResource(R.string.framing_origin_custom)
                                    ConfigOrigin.ALBUM -> stringResource(R.string.framing_origin_album, albumName)
                                    ConfigOrigin.GLOBAL -> stringResource(R.string.framing_origin_global)
                                }
                                val typeLabel = when (editingMedia?.mediaType) {
                                    MediaType.PHOTO -> stringResource(R.string.media_type_photo)
                                    MediaType.VIDEO -> stringResource(R.string.media_type_video)
                                    null -> albumName
                                }
                                Text(
                                    text = stringResource(R.string.framing_media_meta, typeLabel, originLabel),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (editingMedia != null) {
                                FavoriteStarIconButton(
                                    isFavorite = editingMedia.isFavorite,
                                    onClick = { onToggleFavorite(editingMedia.id) },
                                )
                            }
                            FilledTonalButton(
                                onClick = { showMediaPicker = true },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Icon(Icons.Default.Collections, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.framing_action_choose), maxLines = 1, softWrap = false)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            if (!isFullscreenPreview) {
                                LiveGlPreviewSurface(
                                    media = editingMedia,
                                    visualConfig = draftConfig,
                                    parallaxPreviewOffset = parallaxTestOffset,
                                    snapFeedback = snapFeedback,
                                    showZoomBadge = isGestureZooming,
                                    scrubVideoPositionMs = scrubVideoPositionMs,
                                    seekOnResumeMs = seekOnResumeMs,
                                    seekOnResumeNonce = seekOnResumeNonce,
                                    onMediaDimensionsReady = { w, h ->
                                        mediaLogicalW = w
                                        mediaLogicalH = h
                                    },
                                    onVideoDurationReady = { dur ->
                                        videoDurationMs = dur
                                    },
                                    onGestureStart = onPreviewGestureStart,
                                    onGestureEnd = onPreviewGestureEnd,
                                    onTransformGesture = onTransformGesture,
                                    eyedropperActive = isEyedropperActive,
                                    onEyedropperColorSampled = onEyedropperColorSampled,
                                    modifier = Modifier.height(previewSize.pinnedHeightDp.dp),
                                )
                            } else {
                                Spacer(modifier = Modifier.height(previewSize.pinnedHeightDp.dp))
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    PreviewSize.entries.forEachIndexed { idx, sz ->
                                        FilterChip(
                                            selected = previewSizeIndex == idx,
                                            onClick = { previewSizeIndex = idx },
                                            label = { Text(stringResource(sz.labelRes), maxLines = 1, softWrap = false) },
                                        )
                                    }
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    AssistChip(
                                        onClick = { isFloatingPip = true },
                                        label = { Text(stringResource(R.string.framing_action_floating), maxLines = 1, softWrap = false) },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Default.PictureInPictureAlt,
                                                contentDescription = stringResource(R.string.cd_framing_floating_preview),
                                                modifier = Modifier.size(16.dp),
                                            )
                                        },
                                    )
                                    FilledTonalIconButton(
                                        onClick = { isFullscreenPreview = true },
                                        modifier = Modifier.size(36.dp),
                                    ) {
                                        Icon(
                                            Icons.Default.OpenInFull,
                                            contentDescription = stringResource(R.string.cd_framing_expand_fullscreen),
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }

                        if (framing.parallaxEnabled) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(stringResource(R.string.framing_parallax_page_start), style = MaterialTheme.typography.labelSmall)
                                Slider(
                                    value = parallaxTestOffset,
                                    onValueChange = { parallaxTestOffset = it },
                                    valueRange = 0f..1f,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(stringResource(R.string.framing_parallax_page_end), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
            } else {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = editingMedia?.displayName ?: stringResource(R.string.framing_no_media_short),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = stringResource(R.string.framing_floating_preview_active),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (editingMedia != null) {
                            FavoriteStarIconButton(
                                isFavorite = editingMedia.isFavorite,
                                onClick = { onToggleFavorite(editingMedia.id) },
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FilledTonalButton(
                                onClick = { showMediaPicker = true },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Text(stringResource(R.string.framing_action_choose), maxLines = 1, softWrap = false)
                            }
                            AssistChip(
                                onClick = { isFloatingPip = false },
                                label = { Text(stringResource(R.string.framing_action_pin), maxLines = 1, softWrap = false) },
                                leadingIcon = {
                                    Icon(Icons.Default.PushPin, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                            )
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
            }

            // Scrollable Controls Area
            val scrollState = rememberScrollState()
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .onGloballyPositioned { coords ->
                        scrollViewportBounds = coords.boundsInRoot()
                    }
                    .verticalScroll(scrollState)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Quick action row: Undo / Redo · Reset cadrage (+ contextual "Fond en cours" only when different)
                val showReturnToLiveChip = liveMediaId != null && editingMedia?.id != liveMediaId
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    item {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FilledTonalIconButton(
                                onClick = onUndoLastEdit,
                                enabled = undoCount > 0,
                                modifier = Modifier.size(40.dp),
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.Undo,
                                    contentDescription = stringResource(R.string.action_undo),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            FilledTonalIconButton(
                                onClick = onRedoLastEdit,
                                enabled = redoCount > 0,
                                modifier = Modifier.size(40.dp),
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.Redo,
                                    contentDescription = stringResource(R.string.action_redo),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                    if (showReturnToLiveChip) {
                        item {
                            AssistChip(
                                onClick = onSelectCurrentLiveMedia,
                                label = { Text(stringResource(R.string.framing_action_current_wallpaper)) },
                            )
                        }
                    }
                    item {
                        AssistChip(
                            onClick = {
                                performConfirmHaptic()
                                onUpdateDraftFraming(FramingConfig(), false)
                            },
                            label = { Text(stringResource(R.string.framing_action_reset_framing)) },
                            leadingIcon = {
                                Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                        )
                    }
                }

                // 5 sub-tabs: Framing · Crop · Backdrop · Filters · Transitions
                CustomizeSubTabsRow(
                    subTab = subTab,
                    onSelectSubTab = { subTab = it },
                )

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        when (subTab) {
                            0 -> FramingControlsSection(
                                framing = framing,
                                isVideo = editingMedia?.mediaType == MediaType.VIDEO,
                                videoDurationMs = videoDurationMs,
                                surfaceW = surfaceW,
                                surfaceH = surfaceH,
                                mediaLogicalW = mediaLogicalW,
                                mediaLogicalH = mediaLogicalH,
                                onScrubVideoTo = { posMs ->
                                    scrubVideoPositionMs = posMs
                                },
                                onScrubFinished = { resumeAtMs ->
                                    scrubVideoPositionMs = null
                                    seekOnResumeMs = resumeAtMs
                                    seekOnResumeNonce++
                                },
                                onSnapPulse = { fb ->
                                    snapFeedback = fb
                                    snapPulseCounter++
                                },
                                onChange = { updated, isContinuous ->
                                    applyFramingWithBounds(updated, isContinuous)
                                },
                            )

                            2 -> BackdropControlsSection(
                                framing = framing,
                                canUseEyedropper = editingMedia != null,
                                isEyedropperActive = isEyedropperActive,
                                onToggleEyedropper = { isEyedropperActive = !isEyedropperActive },
                                onCancelEyedropper = { isEyedropperActive = false },
                                onChange = { updated, isContinuous ->
                                    onUpdateDraftFraming(updated, isContinuous)
                                },
                            )

                            3 -> FilterControlsSection(
                                filters = filters,
                                onChange = onUpdateDraftFilters,
                            )

                            4 -> TransitionsControlsSection(
                                settings = settings,
                                onTransitionModeSelected = onTransitionModeSelected,
                                onTransitionDurationChanged = onTransitionDurationChanged,
                            )
                        }
                    }
                }

                // Save & scope actions (shown for Cadrage / Fond / Filtres)
                if (subTab != 4) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        ),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val saveButtonState = when {
                                isSaveConfirmed -> SaveButtonState.CONFIRMED
                                hasUnsavedDraftChanges -> SaveButtonState.MODIFIED
                                else -> SaveButtonState.DEFAULT
                            }

                            Button(
                                onClick = triggerSaveForMedia,
                                enabled = editingMedia != null,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = saveContainerColor,
                                    contentColor = saveContentColor,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onGloballyPositioned { coords ->
                                        saveButtonBounds = coords.boundsInRoot()
                                    },
                            ) {
                                AnimatedContent(
                                    targetState = saveButtonState,
                                    transitionSpec = {
                                        (fadeIn() + scaleIn(initialScale = 0.92f)) togetherWith
                                            (fadeOut() + scaleOut(targetScale = 0.92f))
                                    },
                                    label = "saveButtonContent",
                                ) { state ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                    ) {
                                        when (state) {
                                            SaveButtonState.CONFIRMED -> {
                                                Icon(
                                                    Icons.Default.Check,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(stringResource(R.string.framing_save_confirmed), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }

                                            SaveButtonState.MODIFIED -> {
                                                Icon(
                                                    Icons.Default.Save,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    stringResource(R.string.framing_save_changes),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Box(
                                                    modifier = Modifier
                                                        .size(7.dp)
                                                        .clip(CircleShape)
                                                        .background(MaterialTheme.colorScheme.tertiaryContainer),
                                                )
                                            }

                                            SaveButtonState.DEFAULT -> {
                                                Icon(
                                                    Icons.Default.Save,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    stringResource(R.string.framing_save_for_media),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            FilledTonalButton(
                                onClick = {
                                    performConfirmHaptic()
                                    onStartFromThisWallpaper()
                                },
                                enabled = editingMedia != null,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(
                                    Icons.Default.PlayCircleOutline,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    stringResource(R.string.framing_start_from_wallpaper),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            OutlinedButton(
                                onClick = { showApplyAlbumDialog = true },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    stringResource(R.string.framing_apply_to_album, albumName),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                TextButton(
                                    onClick = {
                                        performConfirmHaptic()
                                        onSaveGlobalDefault()
                                    },
                                ) {
                                    Text(stringResource(R.string.framing_set_global_default))
                                }
                                if (editingMedia != null &&
                                    (draftConfig.framingOrigin == ConfigOrigin.MEDIA ||
                                        draftConfig.filterOrigin == ConfigOrigin.MEDIA)
                                ) {
                                    TextButton(
                                        onClick = {
                                            performConfirmHaptic()
                                            onResetMediaOverride()
                                        },
                                    ) {
                                        Text(stringResource(R.string.framing_remove_customization))
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(if (isFloatingPip) 240.dp else 24.dp))
            }
            }
        }

        // Quick floating save button when the bottom save button is scrolled out of view
        AnimatedVisibility(
            visible = !isBottomSaveVisible &&
                subTab != 1 &&
                subTab != 4 &&
                !isFullscreenPreview &&
                editingMedia != null,
            enter = fadeIn() + scaleIn(),
            exit = fadeOut() + scaleOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = floatingSaveBottomPadding),
        ) {
            Box {
                SmallFloatingActionButton(
                    onClick = triggerSaveForMedia,
                    containerColor = saveContainerColor,
                    contentColor = saveContentColor,
                    modifier = Modifier.size(48.dp),
                ) {
                    AnimatedContent(
                        targetState = isSaveConfirmed,
                        transitionSpec = {
                            (fadeIn() + scaleIn(initialScale = 0.85f)) togetherWith
                                (fadeOut() + scaleOut(targetScale = 0.85f))
                        },
                        label = "floatingSaveIcon",
                    ) { confirmed ->
                        Icon(
                            imageVector = if (confirmed) Icons.Default.Check else Icons.Default.Save,
                            contentDescription = stringResource(
                                if (confirmed) R.string.timer_saved_cd else R.string.framing_save_for_media,
                            ),
                        )
                    }
                }
                if (hasUnsavedDraftChanges && !isSaveConfirmed) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 2.dp, y = (-2).dp)
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.tertiaryContainer)
                            .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape),
                    )
                }
            }
        }

        // Draggable Floating PiP Preview Window
        if (isFloatingPip && !isFullscreenPreview && subTab != 1) {
            val maxX = (containerWidthPx - pipWidthPx).coerceAtLeast(0).toFloat()
            val maxY = (containerHeightPx - pipHeightPx).coerceAtLeast(0).toFloat()
            val clampedX = pipOffsetX.coerceIn(0f, maxX)
            val clampedY = pipOffsetY.coerceIn(0f, maxY)

            Card(
                modifier = Modifier
                    .offset { IntOffset(clampedX.roundToInt(), clampedY.roundToInt()) }
                    .onSizeChanged {
                        pipWidthPx = it.width.coerceAtLeast(1)
                        pipHeightPx = it.height.coerceAtLeast(1)
                    },
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                ),
            ) {
                Column(
                    modifier = Modifier.padding(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .pointerInput(Unit) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    pipOffsetX = (pipOffsetX + dragAmount.x).coerceIn(0f, maxX)
                                    pipOffsetY = (pipOffsetY + dragAmount.y).coerceIn(0f, maxY)
                                }
                            }
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Icon(
                            Icons.Default.DragIndicator,
                            contentDescription = stringResource(R.string.cd_framing_drag_preview),
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = stringResource(previewSize.labelRes),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable {
                                    previewSizeIndex = (previewSizeIndex + 1) % PreviewSize.entries.size
                                }
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                        IconButton(
                            onClick = { isFullscreenPreview = true },
                            modifier = Modifier.size(24.dp),
                        ) {
                            Icon(
                                Icons.Default.OpenInFull,
                                contentDescription = stringResource(R.string.cd_framing_expand_preview),
                                modifier = Modifier.size(14.dp),
                            )
                        }
                        IconButton(
                            onClick = { isFloatingPip = false },
                            modifier = Modifier.size(24.dp),
                        ) {
                            Icon(
                                Icons.Default.PushPin,
                                contentDescription = stringResource(R.string.cd_framing_pin_top),
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }

                    LiveGlPreviewSurface(
                        media = editingMedia,
                        visualConfig = draftConfig,
                        parallaxPreviewOffset = parallaxTestOffset,
                        snapFeedback = snapFeedback,
                        showZoomBadge = isGestureZooming,
                        scrubVideoPositionMs = scrubVideoPositionMs,
                        seekOnResumeMs = seekOnResumeMs,
                        seekOnResumeNonce = seekOnResumeNonce,
                        onMediaDimensionsReady = { w, h ->
                            mediaLogicalW = w
                            mediaLogicalH = h
                        },
                        onVideoDurationReady = { dur ->
                            videoDurationMs = dur
                        },
                        onGestureStart = onPreviewGestureStart,
                        onGestureEnd = onPreviewGestureEnd,
                        onTransformGesture = onTransformGesture,
                        eyedropperActive = isEyedropperActive,
                        onEyedropperColorSampled = onEyedropperColorSampled,
                        modifier = Modifier.height(previewSize.pipHeightDp.dp),
                    )
                }
            }
        }

        // Fullscreen interactive framing canvas for comfortable two-finger pinch-to-zoom, pan & rotate
        if (isFullscreenPreview) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.94f))
                    .padding(12.dp),
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(
                                R.string.framing_fullscreen_status,
                                String.format(Locale.getDefault(), "%.2f", framing.zoom),
                                framing.rotationDegrees.roundToInt(),
                            ),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (isEyedropperActive) {
                                AssistChip(
                                    onClick = { isEyedropperActive = false },
                                    label = {
                                        Text(
                                            stringResource(R.string.backdrop_eyedropper_cancel),
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Default.Colorize,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    },
                                )
                            }
                            FilterChip(
                                selected = framing.constrainToBounds,
                                onClick = {
                                    applyFramingWithBounds(
                                        framing.copy(constrainToBounds = !framing.constrainToBounds),
                                        false,
                                    )
                                },
                                label = {
                                    Text(
                                        stringResource(
                                            if (framing.constrainToBounds) {
                                                R.string.framing_bounds_constrained
                                            } else {
                                                R.string.framing_bounds_free
                                            },
                                        ),
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        if (framing.constrainToBounds) Icons.Default.Lock else Icons.Default.LockOpen,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                            )
                            FilledTonalButton(
                                onClick = { isFullscreenPreview = false },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            ) {
                                Icon(
                                    Icons.Default.CloseFullscreen,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.framing_action_collapse), maxLines = 1, softWrap = false)
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        LiveGlPreviewSurface(
                            media = editingMedia,
                            visualConfig = draftConfig,
                            parallaxPreviewOffset = parallaxTestOffset,
                            snapFeedback = snapFeedback,
                            showZoomBadge = isGestureZooming,
                            scrubVideoPositionMs = scrubVideoPositionMs,
                            seekOnResumeMs = seekOnResumeMs,
                            seekOnResumeNonce = seekOnResumeNonce,
                            onMediaDimensionsReady = { w, h ->
                                mediaLogicalW = w
                                mediaLogicalH = h
                            },
                            onVideoDurationReady = { dur ->
                                videoDurationMs = dur
                            },
                            onGestureStart = onPreviewGestureStart,
                            onGestureEnd = onPreviewGestureEnd,
                            onTransformGesture = onTransformGesture,
                            eyedropperActive = isEyedropperActive,
                            onEyedropperColorSampled = onEyedropperColorSampled,
                            modifier = Modifier.fillMaxHeight(),
                        )
                    }

                    Text(
                        text = stringResource(
                            if (isEyedropperActive) {
                                R.string.backdrop_eyedropper_hint
                            } else {
                                R.string.framing_fullscreen_gesture_hint
                            },
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.72f),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val compactPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FilledTonalIconButton(
                                onClick = onUndoLastEdit,
                                enabled = undoCount > 0,
                                modifier = Modifier.size(42.dp),
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.Undo,
                                    contentDescription = stringResource(R.string.action_undo),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            FilledTonalIconButton(
                                onClick = onRedoLastEdit,
                                enabled = redoCount > 0,
                                modifier = Modifier.size(42.dp),
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.Redo,
                                    contentDescription = stringResource(R.string.action_redo),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                performConfirmHaptic()
                                onUpdateDraftFraming(FramingConfig(), false)
                            },
                            contentPadding = compactPadding,
                            modifier = Modifier.weight(0.8f),
                        ) {
                            Text(stringResource(R.string.framing_action_reset_short), maxLines = 1, softWrap = false)
                        }
                        Button(
                            onClick = {
                                performConfirmHaptic()
                                onSaveForMedia()
                                isFullscreenPreview = false
                            },
                            enabled = editingMedia != null,
                            contentPadding = compactPadding,
                            modifier = Modifier.weight(1.3f),
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.action_save), maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }

    if (showMediaPicker) {
        MediaPickerBottomSheet(
            title = stringResource(R.string.media_picker_title),
            mediaList = albumMedia,
            selectedMediaId = editingMedia?.id,
            onDismiss = { showMediaPicker = false },
            onPick = { item ->
                onSelectMediaToEdit(item)
                showMediaPicker = false
            },
            onToggleFavorite = onToggleFavorite,
        )
    }

    if (showApplyAlbumDialog) {
        ApplyToAlbumConfirmDialog(
            albumName = albumName,
            onDismiss = { showApplyAlbumDialog = false },
            onConfirm = { clearOverrides ->
                performConfirmHaptic()
                onApplyToAlbum(clearOverrides)
                showApplyAlbumDialog = false
            },
        )
    }
}

@Composable
private fun FavoriteStarIconButton(
    isFavorite: Boolean,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(36.dp),
    ) {
        Icon(
            imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
            contentDescription = stringResource(
                if (isFavorite) R.string.cd_remove_favorite else R.string.cd_add_favorite,
            ),
            tint = if (isFavorite) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.size(20.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TransitionsControlsSection(
    settings: AppSettings,
    onTransitionModeSelected: (TransitionMode) -> Unit,
    onTransitionDurationChanged: (Int) -> Unit,
) {
    val transitionOptions = listOf(
        TransitionMode.CUT to R.string.transition_none,
        TransitionMode.CROSSFADE to R.string.transition_crossfade,
        TransitionMode.FADE_BLACK to R.string.transition_fade_black,
        TransitionMode.ZOOM_FADE to R.string.transition_zoom_fade,
        TransitionMode.SLIDE to R.string.transition_slide,
        TransitionMode.RANDOM to R.string.transition_random,
    )

    Text(
        text = stringResource(R.string.transitions_section_title),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
    )
    Text(
        text = stringResource(R.string.transitions_section_desc),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        transitionOptions.forEach { (mode, labelRes) ->
            FilterChip(
                selected = settings.transitionMode == mode,
                onClick = { onTransitionModeSelected(mode) },
                label = { Text(stringResource(labelRes)) },
            )
        }
    }

    if (settings.transitionMode != TransitionMode.CUT) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(stringResource(R.string.transitions_duration_label), style = MaterialTheme.typography.bodyMedium)
            Text(
                stringResource(R.string.transitions_duration_value, settings.transitionDurationMs),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Slider(
            value = settings.transitionDurationMs.toFloat(),
            onValueChange = { onTransitionDurationChanged(it.roundToInt()) },
            valueRange = 150f..1000f,
        )
        Text(
            text = stringResource(R.string.transitions_battery_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FramingControlsSection(
    framing: FramingConfig,
    isVideo: Boolean,
    videoDurationMs: Long,
    surfaceW: Int,
    surfaceH: Int,
    mediaLogicalW: Int,
    mediaLogicalH: Int,
    onScrubVideoTo: (Long) -> Unit,
    onScrubFinished: (resumeAtMs: Long) -> Unit,
    onSnapPulse: (SnapFeedback) -> Unit,
    onChange: (FramingConfig, Boolean) -> Unit,
) {
    if (isVideo && videoDurationMs > 500L) {
        VideoTrimSection(
            framing = framing,
            durationMs = videoDurationMs,
            onScrubVideoTo = onScrubVideoTo,
            onScrubFinished = onScrubFinished,
            onChange = onChange,
        )
        HorizontalDivider()
    }

    val bounds = remember(
        framing.fitMode,
        framing.zoom,
        framing.rotationDegrees,
        framing.fitAfterRotation,
        framing.cropLeft,
        framing.cropTop,
        framing.cropRight,
        framing.cropBottom,
        surfaceW,
        surfaceH,
        mediaLogicalW,
        mediaLogicalH,
    ) {
        FramingBoundsMath.computeOffsetBounds(
            framing = framing,
            surfaceWidth = surfaceW,
            surfaceHeight = surfaceH,
            logicalMediaWidth = mediaLogicalW,
            logicalMediaHeight = mediaLogicalH,
        )
    }
    val sliderLimitX = if (framing.constrainToBounds) bounds.maxOffsetX.coerceAtLeast(0.01f) else 1.5f
    val sliderLimitY = if (framing.constrainToBounds) bounds.maxOffsetY.coerceAtLeast(0.01f) else 1.5f

    Text(stringResource(R.string.framing_fit_mode_label), style = MaterialTheme.typography.labelLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
            FitMode.CROP to R.string.framing_fit_crop,
            FitMode.FIT to R.string.framing_fit_fit,
            FitMode.STRETCH to R.string.framing_fit_stretch,
        ).forEach { (mode, labelRes) ->
            FilterChip(
                selected = framing.fitMode == mode,
                onClick = { onChange(framing.copy(fitMode = mode), false) },
                label = { Text(stringResource(labelRes)) },
            )
        }
    }

    Text(stringResource(R.string.framing_bounds_label), style = MaterialTheme.typography.labelLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = !framing.constrainToBounds,
            onClick = { onChange(framing.copy(constrainToBounds = false), false) },
            label = { Text(stringResource(R.string.framing_bounds_free_default)) },
            leadingIcon = { Icon(Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp)) },
        )
        FilterChip(
            selected = framing.constrainToBounds,
            onClick = { onChange(framing.copy(constrainToBounds = true), false) },
            label = { Text(stringResource(R.string.framing_bounds_constrained)) },
            leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp)) },
        )
    }
    Text(
        text = stringResource(
            if (framing.constrainToBounds) {
                R.string.framing_bounds_constrained_desc
            } else {
                R.string.framing_bounds_free_desc
            },
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    val zoomLabel = stringResource(R.string.framing_zoom_label)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(zoomLabel, style = MaterialTheme.typography.bodyMedium)
                Text(
                    text = stringResource(
                        R.string.framing_zoom_value,
                        String.format(Locale.getDefault(), "%.2f", framing.zoom),
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onChange(framing.copy(zoom = 1.0f), false) }
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        val stepped = (((framing.zoom * 100f).roundToInt() - 1) / 100f).coerceIn(0.25f, 5.0f)
                        onChange(framing.copy(zoom = stepped), false)
                    },
                    enabled = framing.zoom > 0.251f,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(Icons.Default.Remove, contentDescription = stringResource(R.string.cd_framing_zoom_decrease), modifier = Modifier.size(16.dp))
                }
                Text(stringResource(R.string.framing_zoom_step), style = MaterialTheme.typography.labelSmall)
                IconButton(
                    onClick = {
                        val stepped = (((framing.zoom * 100f).roundToInt() + 1) / 100f).coerceIn(0.25f, 5.0f)
                        onChange(framing.copy(zoom = stepped), false)
                    },
                    enabled = framing.zoom < 4.999f,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(Icons.Default.Add, contentDescription = stringResource(R.string.cd_framing_zoom_increase), modifier = Modifier.size(16.dp))
                }
                IconButton(
                    onClick = { onChange(framing.copy(zoom = 1.0f), false) },
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        Icons.Default.RestartAlt,
                        contentDescription = stringResource(R.string.cd_framing_reset_param, zoomLabel),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
        Slider(
            value = framing.zoom,
            onValueChange = { raw ->
                onChange(framing.copy(zoom = FramingBoundsMath.snapZoom(raw)), true)
            },
            valueRange = 0.25f..5.0f,
        )
    }

    SteppedOffsetSlider(
        label = stringResource(R.string.framing_offset_x_label),
        value = framing.offsetX,
        limit = sliderLimitX,
        enabled = !framing.constrainToBounds || bounds.maxOffsetX > 0.005f,
        onStepChange = { stepped ->
            if (stepped == 0f) onSnapPulse(SnapFeedback(snappedX = true))
            onChange(framing.copy(offsetX = stepped), false)
        },
        onSliderChange = { raw ->
            val (snapped, didSnap) = FramingBoundsMath.snapOffsetX(raw)
            if (didSnap) onSnapPulse(SnapFeedback(snappedX = true))
            onChange(framing.copy(offsetX = snapped), true)
        },
        onReset = { onChange(framing.copy(offsetX = 0f), false) },
    )

    SteppedOffsetSlider(
        label = stringResource(R.string.framing_offset_y_label),
        value = framing.offsetY,
        limit = sliderLimitY,
        enabled = !framing.constrainToBounds || bounds.maxOffsetY > 0.005f,
        onStepChange = { stepped ->
            if (stepped == 0f) onSnapPulse(SnapFeedback(snappedY = true))
            onChange(framing.copy(offsetY = stepped), false)
        },
        onSliderChange = { raw ->
            val (snapped, didSnap) = FramingBoundsMath.snapOffsetY(raw)
            if (didSnap) onSnapPulse(SnapFeedback(snappedY = true))
            onChange(framing.copy(offsetY = snapped), true)
        },
        onReset = { onChange(framing.copy(offsetY = 0f), false) },
    )

    Text(stringResource(R.string.framing_rotation_label), style = MaterialTheme.typography.labelLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(-90f, 0f, 90f, 180f).forEach { deg ->
            val degInt = deg.roundToInt()
            val degLabel = if (degInt > 0 && degInt != 180) {
                stringResource(R.string.framing_degrees_positive_value, degInt)
            } else {
                stringResource(R.string.framing_degrees_value, degInt)
            }
            FilterChip(
                selected = framing.rotationDegrees.roundToInt() == degInt,
                onClick = {
                    val nextFitAfterRot = when {
                        deg == 0f -> false
                        kotlin.math.abs(framing.rotationDegrees) < 0.01f -> true
                        else -> framing.fitAfterRotation
                    }
                    onChange(
                        framing.copy(rotationDegrees = deg, fitAfterRotation = nextFitAfterRot),
                        false,
                    )
                },
                label = { Text(degLabel) },
            )
        }
    }
    if (kotlin.math.abs(framing.rotationDegrees) > 0.1f) {
        FilterChip(
            selected = framing.fitAfterRotation,
            onClick = {
                onChange(framing.copy(fitAfterRotation = !framing.fitAfterRotation), false)
            },
            label = { Text(stringResource(R.string.framing_fit_after_rotation)) },
            leadingIcon = if (framing.fitAfterRotation) {
                { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
            } else {
                null
            },
        )
    }
    LabeledSlider(
        label = stringResource(R.string.framing_fine_angle_label),
        valueText = stringResource(R.string.framing_degrees_value, framing.rotationDegrees.roundToInt()),
        value = framing.rotationDegrees,
        valueRange = -180f..180f,
        onValueChange = { raw ->
            val (snapped, _) = FramingBoundsMath.snapRotation(raw)
            val nextFitAfterRot = if (kotlin.math.abs(framing.rotationDegrees) < 0.01f &&
                kotlin.math.abs(snapped) > 0.01f
            ) {
                true
            } else {
                framing.fitAfterRotation
            }
            onChange(framing.copy(rotationDegrees = snapped, fitAfterRotation = nextFitAfterRot), true)
        },
        onReset = { onChange(framing.copy(rotationDegrees = 0f, fitAfterRotation = false), false) },
    )

    HorizontalDivider()

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.framing_parallax_title), style = MaterialTheme.typography.bodyLarge)
            Text(
                text = stringResource(R.string.framing_parallax_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = framing.parallaxEnabled,
            onCheckedChange = { onChange(framing.copy(parallaxEnabled = it), false) },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BackdropControlsSection(
    framing: FramingConfig,
    canUseEyedropper: Boolean,
    isEyedropperActive: Boolean,
    onToggleEyedropper: () -> Unit,
    onCancelEyedropper: () -> Unit,
    onChange: (FramingConfig, Boolean) -> Unit,
) {
    Text(
        text = stringResource(R.string.backdrop_intro),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = framing.backdropMode == BackdropMode.SOLID_COLOR,
            onClick = { onChange(framing.copy(backdropMode = BackdropMode.SOLID_COLOR), false) },
            label = { Text(stringResource(R.string.backdrop_mode_solid)) },
            leadingIcon = { Icon(Icons.Default.Palette, contentDescription = null, modifier = Modifier.size(16.dp)) },
        )
        FilterChip(
            selected = framing.backdropMode == BackdropMode.AMBIENT_BLUR,
            onClick = { onChange(framing.copy(backdropMode = BackdropMode.AMBIENT_BLUR), false) },
            label = { Text(stringResource(R.string.backdrop_mode_ambient_blur)) },
            leadingIcon = { Icon(Icons.Default.BlurOn, contentDescription = null, modifier = Modifier.size(16.dp)) },
        )
    }

    if (framing.backdropMode == BackdropMode.AMBIENT_BLUR) {
        LabeledSlider(
            label = stringResource(R.string.backdrop_ambient_blur_strength),
            valueText = stringResource(R.string.format_percent, (framing.ambientBlurStrength * 100f).roundToInt()),
            value = framing.ambientBlurStrength,
            valueRange = 0f..1f,
            onValueChange = { onChange(framing.copy(ambientBlurStrength = it), true) },
            onReset = { onChange(framing.copy(ambientBlurStrength = 0.55f), false) },
        )
    } else {
        val red = ((framing.backdropColorArgb shr 16) and 0xFF).toInt()
        val green = ((framing.backdropColorArgb shr 8) and 0xFF).toInt()
        val blue = (framing.backdropColorArgb and 0xFF).toInt()
        val formattedHex = String.format(Locale.US, "#%02X%02X%02X", red, green, blue)

        var hexInput by remember(framing.backdropColorArgb) { mutableStateOf(formattedHex) }

        Text(stringResource(R.string.backdrop_quick_palette), style = MaterialTheme.typography.labelLarge)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BACKDROP_PALETTE.forEach { (argb, labelRes) ->
                val isSelected = (framing.backdropColorArgb and 0xFFFFFFL) == (argb and 0xFFFFFFL)
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color(argb))
                        .border(
                            width = if (isSelected) 3.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                            shape = CircleShape,
                        )
                        .clickable { onChange(framing.copy(backdropColorArgb = argb), false) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (isSelected) {
                        val lum = ((((argb shr 16) and 0xFF) * 299 + ((argb shr 8) and 0xFF) * 587 + (argb and 0xFF) * 114) / 1000)
                        Icon(
                            Icons.Default.Check,
                            contentDescription = stringResource(labelRes),
                            tint = if (lum > 140) Color.Black else Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(framing.backdropColorArgb))
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp)),
            )
            OutlinedTextField(
                value = hexInput,
                onValueChange = { raw ->
                    hexInput = raw.uppercase(Locale.US).take(7)
                    val clean = hexInput.removePrefix("#")
                    if (clean.length == 6) {
                        clean.toLongOrNull(16)?.let { rgb ->
                            onChange(framing.copy(backdropColorArgb = 0xFF000000L or rgb), false)
                        }
                    }
                },
                label = { Text(stringResource(R.string.backdrop_hex_label)) },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            FilledTonalIconButton(
                onClick = onToggleEyedropper,
                enabled = canUseEyedropper,
                colors = if (isEyedropperActive) {
                    IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                } else {
                    IconButtonDefaults.filledTonalIconButtonColors()
                },
                modifier = Modifier.size(46.dp),
            ) {
                Icon(
                    Icons.Default.Colorize,
                    contentDescription = stringResource(R.string.backdrop_eyedropper_cd),
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        if (isEyedropperActive) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.backdrop_eyedropper_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onCancelEyedropper) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        }

        RgbChannelSlider(stringResource(R.string.backdrop_channel_red), red) { newR ->
            val argb = 0xFF000000L or (newR.toLong() shl 16) or (green.toLong() shl 8) or blue.toLong()
            onChange(framing.copy(backdropColorArgb = argb), true)
        }
        RgbChannelSlider(stringResource(R.string.backdrop_channel_green), green) { newG ->
            val argb = 0xFF000000L or (red.toLong() shl 16) or (newG.toLong() shl 8) or blue.toLong()
            onChange(framing.copy(backdropColorArgb = argb), true)
        }
        RgbChannelSlider(stringResource(R.string.backdrop_channel_blue), blue) { newB ->
            val argb = 0xFF000000L or (red.toLong() shl 16) or (green.toLong() shl 8) or newB.toLong()
            onChange(framing.copy(backdropColorArgb = argb), true)
        }
    }

    HorizontalDivider()

    LabeledSlider(
        label = stringResource(R.string.backdrop_edge_fade_label),
        valueText = stringResource(R.string.format_percent, (framing.edgeFeatherStrength * 100f).roundToInt()),
        value = framing.edgeFeatherStrength,
        valueRange = 0f..1f,
        onValueChange = { onChange(framing.copy(edgeFeatherStrength = it), true) },
        onReset = { onChange(framing.copy(edgeFeatherStrength = 0f), false) },
    )
    Text(
        text = stringResource(R.string.backdrop_edge_fade_desc),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun RgbChannelSlider(
    label: String,
    value: Int,
    onChange: (Int) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, style = MaterialTheme.typography.bodySmall)
            Text("$value", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.roundToInt().coerceIn(0, 255)) },
            valueRange = 0f..255f,
        )
    }
}

@Composable
private fun FilterControlsSection(
    filters: FilterConfig,
    onChange: (FilterConfig, Boolean) -> Unit,
) {
    LabeledSlider(
        label = stringResource(R.string.filter_brightness_label),
        valueText = stringResource(R.string.format_percent, (filters.brightness * 100f).roundToInt()),
        value = filters.brightness,
        valueRange = -0.5f..0.5f,
        onValueChange = { onChange(filters.copy(brightness = it), true) },
        onReset = { onChange(filters.copy(brightness = 0f), false) },
    )
    LabeledSlider(
        label = stringResource(R.string.filter_contrast_label),
        valueText = stringResource(R.string.format_percent, (filters.contrast * 100f).roundToInt()),
        value = filters.contrast,
        valueRange = 0.5f..2.0f,
        onValueChange = { onChange(filters.copy(contrast = it), true) },
        onReset = { onChange(filters.copy(contrast = 1f), false) },
    )
    LabeledSlider(
        label = stringResource(R.string.filter_saturation_label),
        valueText = stringResource(R.string.format_percent, (filters.saturation * 100f).roundToInt()),
        value = filters.saturation,
        valueRange = 0f..2.0f,
        onValueChange = { onChange(filters.copy(saturation = it), true) },
        onReset = { onChange(filters.copy(saturation = 1f), false) },
    )
    LabeledSlider(
        label = stringResource(R.string.filter_blur_label),
        valueText = stringResource(R.string.format_percent, (filters.blurStrength * 100f).roundToInt()),
        value = filters.blurStrength,
        valueRange = 0f..1f,
        onValueChange = { onChange(filters.copy(blurStrength = it), true) },
        onReset = { onChange(filters.copy(blurStrength = 0f), false) },
    )
    LabeledSlider(
        label = stringResource(R.string.filter_vignette_label),
        valueText = stringResource(R.string.format_percent, (filters.vignetteStrength * 100f).roundToInt()),
        value = filters.vignetteStrength,
        valueRange = 0f..1f,
        onValueChange = { onChange(filters.copy(vignetteStrength = it), true) },
        onReset = { onChange(filters.copy(vignetteStrength = 0f), false) },
    )
    TextButton(onClick = { onChange(FilterConfig(), false) }) {
        Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text(stringResource(R.string.filter_reset_all))
    }
}

@Composable
private fun SteppedOffsetSlider(
    label: String,
    value: Float,
    limit: Float,
    enabled: Boolean,
    onStepChange: (Float) -> Unit,
    onSliderChange: (Float) -> Unit,
    onReset: () -> Unit,
) {
    val valueText = stringResource(R.string.format_percent, (value * 100f).roundToInt())
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (enabled) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(enabled = enabled, onClick = onReset)
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        val stepped = (((value * 100f).roundToInt() - 1) / 100f).coerceIn(-limit, limit)
                        onStepChange(stepped)
                    },
                    enabled = enabled && value > -limit + 0.001f,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        Icons.Default.Remove,
                        contentDescription = stringResource(R.string.cd_framing_offset_decrease, label),
                        modifier = Modifier.size(16.dp),
                    )
                }
                Text(
                    text = stringResource(R.string.framing_offset_step),
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    softWrap = false,
                )
                IconButton(
                    onClick = {
                        val stepped = (((value * 100f).roundToInt() + 1) / 100f).coerceIn(-limit, limit)
                        onStepChange(stepped)
                    },
                    enabled = enabled && value < limit - 0.001f,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = stringResource(R.string.cd_framing_offset_increase, label),
                        modifier = Modifier.size(16.dp),
                    )
                }
                IconButton(
                    onClick = onReset,
                    enabled = enabled,
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        Icons.Default.RestartAlt,
                        contentDescription = stringResource(R.string.cd_framing_reset_param, label),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
        Slider(
            value = value.coerceIn(-limit, limit),
            onValueChange = onSliderChange,
            valueRange = -limit..limit,
            enabled = enabled,
        )
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean = true,
    onValueChange: (Float) -> Unit,
    onReset: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                IconButton(onClick = onReset, enabled = enabled, modifier = Modifier.size(28.dp)) {
                    Icon(
                        Icons.Default.RestartAlt,
                        contentDescription = stringResource(R.string.cd_framing_reset_param, label),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            enabled = enabled,
        )
    }
}

@Composable
private fun VideoTrimSection(
    framing: FramingConfig,
    durationMs: Long,
    onScrubVideoTo: (Long) -> Unit,
    onScrubFinished: (resumeAtMs: Long) -> Unit,
    onChange: (FramingConfig, Boolean) -> Unit,
) {
    val minClipMs = 500L
    val currentStart = framing.videoStartMs.coerceIn(0L, (durationMs - minClipMs).coerceAtLeast(0L))
    val currentEnd = (framing.videoEndMs ?: durationMs).coerceIn(
        (currentStart + minClipMs).coerceAtMost(durationMs),
        durationMs,
    )
    var lastMovedHandleWasEnd by remember { mutableStateOf(false) }

    val clipDurationMs = (currentEnd - currentStart).coerceAtLeast(0L)

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.ContentCut,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.video_trim_title), style = MaterialTheme.typography.labelLarge)
            }
            if (currentStart > 0L || framing.videoEndMs != null) {
                TextButton(
                    onClick = {
                        onChange(framing.copy(videoStartMs = 0L, videoEndMs = null), false)
                        onScrubFinished(0L)
                    },
                ) {
                    Text(stringResource(R.string.video_trim_full))
                }
            }
        }

        Text(
            text = stringResource(
                R.string.video_trim_summary,
                formatTimestamp(clipDurationMs),
                formatTimestamp(durationMs),
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        RangeSlider(
            value = currentStart.toFloat()..currentEnd.toFloat(),
            valueRange = 0f..durationMs.toFloat(),
            onValueChange = { range ->
                val rawStart = range.start.toLong().coerceIn(0L, durationMs)
                val rawEnd = range.endInclusive.toLong().coerceIn(0L, durationMs)
                val startDelta = kotlin.math.abs(rawStart - currentStart)
                val endDelta = kotlin.math.abs(rawEnd - currentEnd)

                val clampedStart: Long
                val clampedEnd: Long
                if (endDelta > startDelta) {
                    lastMovedHandleWasEnd = true
                    clampedStart = rawStart.coerceAtMost((durationMs - minClipMs).coerceAtLeast(0L))
                    clampedEnd = rawEnd.coerceIn((clampedStart + minClipMs).coerceAtMost(durationMs), durationMs)
                    onScrubVideoTo(clampedEnd)
                } else {
                    lastMovedHandleWasEnd = false
                    clampedEnd = rawEnd.coerceAtLeast(minClipMs.coerceAtMost(durationMs))
                    clampedStart = rawStart.coerceIn(0L, (clampedEnd - minClipMs).coerceAtLeast(0L))
                    onScrubVideoTo(clampedStart)
                }

                val storedEnd = if (clampedEnd >= durationMs - 150L) null else clampedEnd
                onChange(
                    framing.copy(
                        videoStartMs = clampedStart,
                        videoEndMs = storedEnd,
                    ),
                    true,
                )
            },
            onValueChangeFinished = {
                val resumeAt = if (lastMovedHandleWasEnd) {
                    (currentEnd - 1_800L).coerceAtLeast(currentStart)
                } else {
                    currentStart
                }
                onScrubFinished(resumeAt)
            },
        )

        // Fine ±0.5s controls for start position
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.video_trim_start_at, formatTimestamp(currentStart)),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        val nextStart = (currentStart - 500L).coerceAtLeast(0L)
                        onChange(framing.copy(videoStartMs = nextStart), false)
                        onScrubFinished(nextStart)
                    },
                    enabled = currentStart > 0L,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(Icons.Default.Remove, contentDescription = stringResource(R.string.cd_video_trim_start_decrease), modifier = Modifier.size(16.dp))
                }
                Text(stringResource(R.string.video_trim_step), style = MaterialTheme.typography.labelSmall)
                IconButton(
                    onClick = {
                        val nextStart = (currentStart + 500L).coerceAtMost((currentEnd - minClipMs).coerceAtLeast(0L))
                        onChange(framing.copy(videoStartMs = nextStart), false)
                        onScrubFinished(nextStart)
                    },
                    enabled = currentStart + minClipMs < currentEnd,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(Icons.Default.Add, contentDescription = stringResource(R.string.cd_video_trim_start_increase), modifier = Modifier.size(16.dp))
                }
            }
        }

        // Fine ±0.5s controls for end position
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.video_trim_end_at, formatTimestamp(currentEnd)),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        val nextEnd = (currentEnd - 500L).coerceAtLeast((currentStart + minClipMs).coerceAtMost(durationMs))
                        val storedEnd = if (nextEnd >= durationMs - 150L) null else nextEnd
                        onChange(framing.copy(videoEndMs = storedEnd), false)
                        onScrubFinished((nextEnd - 1_500L).coerceAtLeast(currentStart))
                    },
                    enabled = currentEnd - minClipMs > currentStart,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(Icons.Default.Remove, contentDescription = stringResource(R.string.cd_video_trim_end_decrease), modifier = Modifier.size(16.dp))
                }
                Text(stringResource(R.string.video_trim_step), style = MaterialTheme.typography.labelSmall)
                IconButton(
                    onClick = {
                        val nextEnd = (currentEnd + 500L).coerceAtMost(durationMs)
                        val storedEnd = if (nextEnd >= durationMs - 150L) null else nextEnd
                        onChange(framing.copy(videoEndMs = storedEnd), false)
                        onScrubFinished((nextEnd - 1_500L).coerceAtLeast(currentStart))
                    },
                    enabled = currentEnd < durationMs,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(Icons.Default.Add, contentDescription = stringResource(R.string.cd_video_trim_end_increase), modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

private fun formatTimestamp(ms: Long): String {
    val safe = ms.coerceAtLeast(0L)
    val totalSeconds = safe / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    val tenths = (safe % 1000L) / 100L
    return String.format(Locale.US, "%02d:%02d.%d", minutes, seconds, tenths)
}

@Composable
private fun ApplyToAlbumConfirmDialog(
    albumName: String,
    onDismiss: () -> Unit,
    onConfirm: (clearIndividualOverrides: Boolean) -> Unit,
) {
    var clearIndividual by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.dialog_apply_album_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.dialog_apply_album_message, albumName))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { clearIndividual = !clearIndividual },
                ) {
                    Checkbox(
                        checked = clearIndividual,
                        onCheckedChange = { clearIndividual = it },
                    )
                    Text(
                        text = stringResource(R.string.dialog_apply_album_overwrite),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(clearIndividual) }) {
                Text(stringResource(R.string.action_apply))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
private fun CustomizeSubTabsRow(
    subTab: Int,
    onSelectSubTab: (Int) -> Unit,
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        item {
            FilterChip(
                selected = subTab == 0,
                onClick = { onSelectSubTab(0) },
                label = { Text(stringResource(R.string.framing_tab_framing)) },
                leadingIcon = {
                    Icon(Icons.Default.CenterFocusStrong, contentDescription = null, modifier = Modifier.size(16.dp))
                },
            )
        }
        item {
            FilterChip(
                selected = subTab == 1,
                onClick = { onSelectSubTab(1) },
                label = { Text(stringResource(R.string.framing_tab_crop)) },
                leadingIcon = {
                    Icon(Icons.Default.Crop, contentDescription = null, modifier = Modifier.size(16.dp))
                },
            )
        }
        item {
            FilterChip(
                selected = subTab == 2,
                onClick = { onSelectSubTab(2) },
                label = { Text(stringResource(R.string.framing_tab_backdrop)) },
                leadingIcon = {
                    Icon(Icons.Default.Palette, contentDescription = null, modifier = Modifier.size(16.dp))
                },
            )
        }
        item {
            FilterChip(
                selected = subTab == 3,
                onClick = { onSelectSubTab(3) },
                label = { Text(stringResource(R.string.framing_tab_filters)) },
                leadingIcon = {
                    Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                },
            )
        }
        item {
            FilterChip(
                selected = subTab == 4,
                onClick = { onSelectSubTab(4) },
                label = { Text(stringResource(R.string.framing_tab_transitions)) },
                leadingIcon = {
                    Icon(Icons.Default.AutoAwesomeMotion, contentDescription = null, modifier = Modifier.size(16.dp))
                },
            )
        }
    }
}

@Composable
private fun InteractiveCropOverlay(
    framing: FramingConfig,
    mediaLogicalW: Int,
    mediaLogicalH: Int,
    onActiveEdgeChanged: (CropEdge) -> Unit,
    onCropChange: (FramingConfig, Boolean) -> Unit,
) {
    val latestFraming by rememberUpdatedState(framing)
    val latestMediaW by rememberUpdatedState(mediaLogicalW)
    val latestMediaH by rememberUpdatedState(mediaLogicalH)
    val latestOnActiveEdgeChanged by rememberUpdatedState(onActiveEdgeChanged)
    val latestOnCropChange by rememberUpdatedState(onCropChange)

    var activeHandle by remember { mutableStateOf<CropHandle?>(null) }
    val activeAccentColor = MaterialTheme.colorScheme.primary

    fun computeMediaBounds(boxW: Float, boxH: Float, mediaW: Int, mediaH: Int): Rect {
        val safeBoxW = boxW.coerceAtLeast(1f)
        val safeBoxH = boxH.coerceAtLeast(1f)
        val boxAspect = safeBoxW / safeBoxH
        val mediaAspect = mediaW.coerceAtLeast(1).toFloat() / mediaH.coerceAtLeast(1).toFloat()
        val drawnW: Float
        val drawnH: Float
        if (mediaAspect > boxAspect) {
            drawnW = safeBoxW
            drawnH = safeBoxW / mediaAspect
        } else {
            drawnH = safeBoxH
            drawnW = safeBoxH * mediaAspect
        }
        val left = (safeBoxW - drawnW) / 2f
        val top = (safeBoxH - drawnH) / 2f
        return Rect(left, top, left + drawnW, top + drawnH)
    }

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                val cornerHitRadiusPx = 28.dp.toPx()
                val edgeHitHalfPx = 22.dp.toPx()
                val edgeSlackPx = 12.dp.toPx()

                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val boxW = size.width.toFloat().coerceAtLeast(1f)
                    val boxH = size.height.toFloat().coerceAtLeast(1f)
                    val mediaBounds = computeMediaBounds(boxW, boxH, latestMediaW, latestMediaH)
                    val drawnW = mediaBounds.width.coerceAtLeast(1f)
                    val drawnH = mediaBounds.height.coerceAtLeast(1f)

                    val startCrop = FramingBoundsMath.sanitizeCrop(latestFraming)
                    val rectLeft = mediaBounds.left + startCrop.left * drawnW
                    val rectRight = mediaBounds.right - startCrop.right * drawnW
                    val rectTop = mediaBounds.top + startCrop.top * drawnH
                    val rectBottom = mediaBounds.bottom - startCrop.bottom * drawnH

                    val pos = down.position
                    val cornerCandidates = listOf(
                        CropHandle.TOP_LEFT to hypot(pos.x - rectLeft, pos.y - rectTop),
                        CropHandle.TOP_RIGHT to hypot(pos.x - rectRight, pos.y - rectTop),
                        CropHandle.BOTTOM_LEFT to hypot(pos.x - rectLeft, pos.y - rectBottom),
                        CropHandle.BOTTOM_RIGHT to hypot(pos.x - rectRight, pos.y - rectBottom),
                    )
                    val bestCorner = cornerCandidates
                        .filter { it.second <= cornerHitRadiusPx }
                        .minByOrNull { it.second }

                    val grabbedHandle: CropHandle? = if (bestCorner != null) {
                        bestCorner.first
                    } else {
                        val edgeCandidates = mutableListOf<Pair<CropHandle, Float>>()
                        if (pos.x in (rectLeft - edgeSlackPx)..(rectRight + edgeSlackPx)) {
                            val dTop = abs(pos.y - rectTop)
                            if (dTop <= edgeHitHalfPx) edgeCandidates.add(CropHandle.TOP to dTop)
                            val dBottom = abs(pos.y - rectBottom)
                            if (dBottom <= edgeHitHalfPx) edgeCandidates.add(CropHandle.BOTTOM to dBottom)
                        }
                        if (pos.y in (rectTop - edgeSlackPx)..(rectBottom + edgeSlackPx)) {
                            val dLeft = abs(pos.x - rectLeft)
                            if (dLeft <= edgeHitHalfPx) edgeCandidates.add(CropHandle.LEFT to dLeft)
                            val dRight = abs(pos.x - rectRight)
                            if (dRight <= edgeHitHalfPx) edgeCandidates.add(CropHandle.RIGHT to dRight)
                        }
                        edgeCandidates.minByOrNull { it.second }?.first
                    }

                    if (grabbedHandle == null) return@awaitEachGesture

                    down.consume()
                    activeHandle = grabbedHandle
                    when (grabbedHandle) {
                        CropHandle.TOP -> latestOnActiveEdgeChanged(CropEdge.TOP)
                        CropHandle.BOTTOM -> latestOnActiveEdgeChanged(CropEdge.BOTTOM)
                        CropHandle.LEFT -> latestOnActiveEdgeChanged(CropEdge.LEFT)
                        CropHandle.RIGHT -> latestOnActiveEdgeChanged(CropEdge.RIGHT)
                        else -> Unit
                    }

                    val startPos = pos
                    val pointerId = down.id
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                            if (!change.pressed) break
                            if (change.positionChanged()) {
                                change.consume()
                                val dxFrac = (change.position.x - startPos.x) / drawnW
                                val dyFrac = (change.position.y - startPos.y) / drawnH

                                var newLeft = startCrop.left
                                var newTop = startCrop.top
                                var newRight = startCrop.right
                                var newBottom = startCrop.bottom

                                when (grabbedHandle) {
                                    CropHandle.LEFT -> {
                                        newLeft = (startCrop.left + dxFrac)
                                            .coerceIn(0f, (FramingBoundsMath.MAX_CROP_MARGIN - startCrop.right).coerceAtLeast(0f))
                                    }
                                    CropHandle.RIGHT -> {
                                        newRight = (startCrop.right - dxFrac)
                                            .coerceIn(0f, (FramingBoundsMath.MAX_CROP_MARGIN - startCrop.left).coerceAtLeast(0f))
                                    }
                                    CropHandle.TOP -> {
                                        newTop = (startCrop.top + dyFrac)
                                            .coerceIn(0f, (FramingBoundsMath.MAX_CROP_MARGIN - startCrop.bottom).coerceAtLeast(0f))
                                    }
                                    CropHandle.BOTTOM -> {
                                        newBottom = (startCrop.bottom - dyFrac)
                                            .coerceIn(0f, (FramingBoundsMath.MAX_CROP_MARGIN - startCrop.top).coerceAtLeast(0f))
                                    }
                                    CropHandle.TOP_LEFT -> {
                                        newLeft = (startCrop.left + dxFrac)
                                            .coerceIn(0f, (FramingBoundsMath.MAX_CROP_MARGIN - startCrop.right).coerceAtLeast(0f))
                                        newTop = (startCrop.top + dyFrac)
                                            .coerceIn(0f, (FramingBoundsMath.MAX_CROP_MARGIN - startCrop.bottom).coerceAtLeast(0f))
                                    }
                                    CropHandle.TOP_RIGHT -> {
                                        newRight = (startCrop.right - dxFrac)
                                            .coerceIn(0f, (FramingBoundsMath.MAX_CROP_MARGIN - startCrop.left).coerceAtLeast(0f))
                                        newTop = (startCrop.top + dyFrac)
                                            .coerceIn(0f, (FramingBoundsMath.MAX_CROP_MARGIN - startCrop.bottom).coerceAtLeast(0f))
                                    }
                                    CropHandle.BOTTOM_LEFT -> {
                                        newLeft = (startCrop.left + dxFrac)
                                            .coerceIn(0f, (FramingBoundsMath.MAX_CROP_MARGIN - startCrop.right).coerceAtLeast(0f))
                                        newBottom = (startCrop.bottom - dyFrac)
                                            .coerceIn(0f, (FramingBoundsMath.MAX_CROP_MARGIN - startCrop.top).coerceAtLeast(0f))
                                    }
                                    CropHandle.BOTTOM_RIGHT -> {
                                        newRight = (startCrop.right - dxFrac)
                                            .coerceIn(0f, (FramingBoundsMath.MAX_CROP_MARGIN - startCrop.left).coerceAtLeast(0f))
                                        newBottom = (startCrop.bottom - dyFrac)
                                            .coerceIn(0f, (FramingBoundsMath.MAX_CROP_MARGIN - startCrop.top).coerceAtLeast(0f))
                                    }
                                }

                                latestOnCropChange(
                                    latestFraming.copy(
                                        cropLeft = newLeft,
                                        cropTop = newTop,
                                        cropRight = newRight,
                                        cropBottom = newBottom,
                                    ),
                                    true,
                                )
                            }
                        }
                    } finally {
                        activeHandle = null
                    }
                }
            },
    ) {
        val mediaBounds = computeMediaBounds(size.width, size.height, mediaLogicalW, mediaLogicalH)
        val crop = FramingBoundsMath.sanitizeCrop(framing)
        val rectLeft = mediaBounds.left + crop.left * mediaBounds.width
        val rectRight = mediaBounds.right - crop.right * mediaBounds.width
        val rectTop = mediaBounds.top + crop.top * mediaBounds.height
        val rectBottom = mediaBounds.bottom - crop.bottom * mediaBounds.height
        val cropW = (rectRight - rectLeft).coerceAtLeast(1f)
        val cropH = (rectBottom - rectTop).coerceAtLeast(1f)

        // Dim excluded areas outside the crop rectangle
        val scrimColor = Color.Black.copy(alpha = 0.62f)
        if (rectTop > 0f) {
            drawRect(scrimColor, topLeft = Offset(0f, 0f), size = Size(size.width, rectTop))
        }
        if (rectBottom < size.height) {
            drawRect(scrimColor, topLeft = Offset(0f, rectBottom), size = Size(size.width, size.height - rectBottom))
        }
        if (rectLeft > 0f) {
            drawRect(scrimColor, topLeft = Offset(0f, rectTop), size = Size(rectLeft, cropH))
        }
        if (rectRight < size.width) {
            drawRect(scrimColor, topLeft = Offset(rectRight, rectTop), size = Size(size.width - rectRight, cropH))
        }

        // Subtle outline of full uncropped media bounds for reference
        drawRect(
            color = Color.White.copy(alpha = 0.18f),
            topLeft = Offset(mediaBounds.left, mediaBounds.top),
            size = Size(mediaBounds.width, mediaBounds.height),
            style = Stroke(width = 1.dp.toPx()),
        )

        // Subtle 3x3 rule-of-thirds grid while dragging any handle
        if (activeHandle != null) {
            val gridColor = Color.White.copy(alpha = 0.45f)
            val gridStroke = 1.dp.toPx()
            for (i in 1..2) {
                val x = rectLeft + cropW * (i / 3f)
                drawLine(gridColor, Offset(x, rectTop), Offset(x, rectBottom), strokeWidth = gridStroke)
                val y = rectTop + cropH * (i / 3f)
                drawLine(gridColor, Offset(rectLeft, y), Offset(rectRight, y), strokeWidth = gridStroke)
            }
        }

        // Crop frame border (shadow + crisp white line)
        val borderShadow = 3.dp.toPx()
        val borderStroke = 1.6.dp.toPx()
        drawRect(
            color = Color.Black.copy(alpha = 0.45f),
            topLeft = Offset(rectLeft, rectTop),
            size = Size(cropW, cropH),
            style = Stroke(width = borderShadow),
        )
        drawRect(
            color = Color.White,
            topLeft = Offset(rectLeft, rectTop),
            size = Size(cropW, cropH),
            style = Stroke(width = borderStroke),
        )

        // 8 draggable handles (4 corners + 4 edge midpoints)
        val cornerLen = minOf(18.dp.toPx(), cropW * 0.32f, cropH * 0.32f)
        val edgeBarHalf = minOf(12.dp.toPx(), cropW * 0.22f, cropH * 0.22f)
        val handleStroke = 3.6.dp.toPx()
        val handleShadow = 5.6.dp.toPx()
        val inset = handleStroke * 0.5f

        val cLeft = rectLeft + inset
        val cRight = rectRight - inset
        val cTop = rectTop + inset
        val cBottom = rectBottom - inset

        fun drawHandleSegment(start: Offset, end: Offset, isSelected: Boolean) {
            drawLine(
                color = Color.Black.copy(alpha = 0.55f),
                start = start,
                end = end,
                strokeWidth = handleShadow,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = if (isSelected) activeAccentColor else Color.White,
                start = start,
                end = end,
                strokeWidth = handleStroke,
                cap = StrokeCap.Round,
            )
        }

        // Top-left corner
        val tlSel = activeHandle == CropHandle.TOP_LEFT
        drawHandleSegment(Offset(cLeft, cTop), Offset(cLeft + cornerLen, cTop), tlSel)
        drawHandleSegment(Offset(cLeft, cTop), Offset(cLeft, cTop + cornerLen), tlSel)

        // Top-right corner
        val trSel = activeHandle == CropHandle.TOP_RIGHT
        drawHandleSegment(Offset(cRight, cTop), Offset(cRight - cornerLen, cTop), trSel)
        drawHandleSegment(Offset(cRight, cTop), Offset(cRight, cTop + cornerLen), trSel)

        // Bottom-left corner
        val blSel = activeHandle == CropHandle.BOTTOM_LEFT
        drawHandleSegment(Offset(cLeft, cBottom), Offset(cLeft + cornerLen, cBottom), blSel)
        drawHandleSegment(Offset(cLeft, cBottom), Offset(cLeft, cBottom - cornerLen), blSel)

        // Bottom-right corner
        val brSel = activeHandle == CropHandle.BOTTOM_RIGHT
        drawHandleSegment(Offset(cRight, cBottom), Offset(cRight - cornerLen, cBottom), brSel)
        drawHandleSegment(Offset(cRight, cBottom), Offset(cRight, cBottom - cornerLen), brSel)

        // 4 edge midpoint bars
        val midX = (rectLeft + rectRight) / 2f
        val midY = (rectTop + rectBottom) / 2f
        drawHandleSegment(Offset(midX - edgeBarHalf, cTop), Offset(midX + edgeBarHalf, cTop), activeHandle == CropHandle.TOP)
        drawHandleSegment(Offset(midX - edgeBarHalf, cBottom), Offset(midX + edgeBarHalf, cBottom), activeHandle == CropHandle.BOTTOM)
        drawHandleSegment(Offset(cLeft, midY - edgeBarHalf), Offset(cLeft, midY + edgeBarHalf), activeHandle == CropHandle.LEFT)
        drawHandleSegment(Offset(cRight, midY - edgeBarHalf), Offset(cRight, midY + edgeBarHalf), activeHandle == CropHandle.RIGHT)
    }
}
