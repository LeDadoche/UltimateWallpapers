// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers.ui.framing

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.ultimatewallpapers.R
import io.github.ultimatewallpapers.data.db.MediaItemEntity
import io.github.ultimatewallpapers.data.model.AppSettings
import io.github.ultimatewallpapers.data.model.BackdropMode
import io.github.ultimatewallpapers.data.model.EffectiveVisualConfig
import io.github.ultimatewallpapers.data.model.FilterConfig
import io.github.ultimatewallpapers.data.model.FitMode
import io.github.ultimatewallpapers.data.model.FramingConfig
import io.github.ultimatewallpapers.data.model.MediaType
import io.github.ultimatewallpapers.data.model.TransitionMode
import io.github.ultimatewallpapers.ui.BackButton
import io.github.ultimatewallpapers.ui.EditorNavigation
import io.github.ultimatewallpapers.wallpaper.gl.FramingBoundsMath
import io.github.ultimatewallpapers.wallpaper.gl.SnapFeedback
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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

private enum class PreviewSize(val labelRes: Int, val pipHeightDp: Int) {
    SMALL(R.string.framing_preview_size_s, 155),
    MEDIUM(R.string.framing_preview_size_m, 215),
    LARGE(R.string.framing_preview_size_l, 275),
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

private enum class EditorTab(val labelRes: Int, val icon: ImageVector) {
    FRAMING(R.string.framing_tab_framing, Icons.Default.OpenWith),
    EFFECTS(R.string.editor_tab_effects, Icons.Default.Tune),
    CROP(R.string.editor_tab_crop, Icons.Default.Crop),
    MORE(R.string.editor_tab_more, Icons.Default.MoreHoriz),
}

/** Same height for the three usual tabs, so that the preview does not move from one to the other. */
private val CONTROLS_HEIGHT = 286.dp
private val MORE_CONTROLS_HEIGHT = 330.dp
private val ROW_HEIGHT = 44.dp

/** Wide enough for the names of the settings, also when Android enlarges the texts. */
private val LABEL_WIDTH: Dp
    @Composable get() = 80.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.4f)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FramingEditorTab(
    albumName: String,
    albumMedia: List<MediaItemEntity>,
    queue: List<MediaItemEntity>,
    queueAnchor: Int,
    editingMedia: MediaItemEntity?,
    previousMediaId: Long?,
    liveMediaId: Long?,
    draftConfig: EffectiveVisualConfig,
    isSaving: Boolean,
    onlyUnframed: Boolean,
    undoCount: Int,
    redoCount: Int,
    settings: AppSettings,
    onBack: () -> Unit,
    onGoToNeighbor: (forward: Boolean) -> Unit,
    onOnlyUnframedChanged: (Boolean) -> Unit,
    onSelectMediaToEdit: (MediaItemEntity) -> Unit,
    onSelectCurrentLiveMedia: () -> Unit,
    canReturnToLeftMedia: Boolean,
    onReturnToLeftMedia: () -> Unit,
    onUpdateDraftFraming: (FramingConfig, Boolean) -> Unit,
    onUpdateDraftFilters: (FilterConfig, Boolean) -> Unit,
    onUndoLastEdit: () -> Unit,
    onRedoLastEdit: () -> Unit,
    onResetAll: () -> Unit,
    onCopySettingsFrom: (MediaItemEntity) -> Unit,
    onCopySettingsTo: (Set<Long>) -> Unit,
    onTransitionModeSelected: (TransitionMode) -> Unit,
    onTransitionDurationChanged: (Int) -> Unit,
    onStartFromThisWallpaper: () -> Unit,
    onResetMediaOverride: () -> Unit,
    onApplyToAlbum: (clearIndividualOverrides: Boolean) -> Unit,
    onSaveGlobalDefault: () -> Unit,
    onToggleFavorite: (Long) -> Unit,
) {
    val view = LocalView.current
    val performConfirmHaptic = {
        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
    }
    val displayMetrics = LocalContext.current.resources.displayMetrics
    val surfaceW = displayMetrics.widthPixels.coerceAtLeast(1)
    val surfaceH = displayMetrics.heightPixels.coerceAtLeast(1)
    val screenAspect = (surfaceW.toFloat() / surfaceH.toFloat()).coerceIn(0.35f, 0.85f)

    // Stays open from one photo to the next
    var tab by rememberSaveable { mutableStateOf(EditorTab.FRAMING) }
    var cropPreviewWithEffects by rememberSaveable { mutableStateOf(false) }
    var isFloatingPreviewChosen by rememberSaveable { mutableStateOf(false) }
    // The crop handles need the large preview
    val isFloatingPip = isFloatingPreviewChosen && tab != EditorTab.CROP
    var previewSizeIndex by rememberSaveable { mutableIntStateOf(1) }
    var isFullscreenPreview by rememberSaveable { mutableStateOf(false) }
    var parallaxTestOffset by remember { mutableFloatStateOf(0.5f) }
    var showMediaPicker by remember { mutableStateOf(false) }
    // Both act on the photo they were opened for, so they close if the editor moves on to another one
    var showApplyAlbumDialog by remember(editingMedia?.id) { mutableStateOf(false) }
    var showCopySheet by remember(editingMedia?.id) { mutableStateOf(false) }
    var isBackdropOpen by rememberSaveable { mutableStateOf(false) }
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

    LaunchedEffect(tab, isBackdropOpen, framing.backdropMode) {
        if (tab != EditorTab.FRAMING || !isBackdropOpen || framing.backdropMode != BackdropMode.SOLID_COLOR) {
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
    // Until it is dragged, the window stays at the bottom right of the settings, clear of the header and the arrows
    var isPipDragged by remember { mutableStateOf(false) }
    var controlsBottomPx by remember { mutableIntStateOf(0) }
    var pipOffsetX by remember { mutableFloatStateOf(0f) }
    var pipOffsetY by remember { mutableFloatStateOf(0f) }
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

    val showsCropHandles = tab == EditorTab.CROP && !cropPreviewWithEffects && editingMedia != null
    // While cropping, the whole photo is shown, without anything else applied to it
    val cropConfig = remember(framing.videoStartMs, framing.videoEndMs) {
        EffectiveVisualConfig(
            framing = FramingConfig(
                fitMode = FitMode.FIT,
                videoStartMs = framing.videoStartMs,
                videoEndMs = framing.videoEndMs,
            ),
            filters = FilterConfig(),
        )
    }

    val preview: @Composable (Modifier, Boolean) -> Unit = { modifier, withCropHandles ->
        LiveGlPreviewSurface(
            media = editingMedia,
            visualConfig = if (withCropHandles) cropConfig else draftConfig,
            parallaxPreviewOffset = parallaxTestOffset,
            snapFeedback = if (withCropHandles) SnapFeedback() else snapFeedback,
            showZoomBadge = !withCropHandles && isGestureZooming,
            gesturesEnabled = !withCropHandles,
            enforceScreenAspect = !withCropHandles,
            scrubVideoPositionMs = scrubVideoPositionMs,
            seekOnResumeMs = seekOnResumeMs,
            seekOnResumeNonce = seekOnResumeNonce,
            onMediaDimensionsReady = { w, h ->
                mediaLogicalW = w
                mediaLogicalH = h
            },
            onVideoDurationReady = { videoDurationMs = it },
            onGestureStart = onPreviewGestureStart,
            onGestureEnd = onPreviewGestureEnd,
            onTransformGesture = onTransformGesture,
            eyedropperActive = isEyedropperActive,
            onEyedropperColorSampled = onEyedropperColorSampled,
            overlayContent = if (withCropHandles) {
                {
                    InteractiveCropOverlay(
                        framing = framing,
                        mediaLogicalW = mediaLogicalW,
                        mediaLogicalH = mediaLogicalH,
                        onCropChange = { updated, isContinuous -> applyFramingWithBounds(updated, isContinuous) },
                    )
                }
            } else {
                null
            },
            modifier = modifier,
        )
    }

    val currentIndex = remember(queue, queueAnchor, editingMedia?.id) {
        EditorNavigation.occurrenceNear(queue, editingMedia?.id, queueAnchor)
    }
    val hasNeighbor = remember(queue, currentIndex, onlyUnframed) {
        EditorNavigation.neighborInQueue(queue, currentIndex, forward = true, onlyUnframed) != null
    }
    val jumpButton: @Composable () -> Unit = {
        when {
            canReturnToLeftMedia -> JumpButton(R.string.editor_return, Icons.Default.History, onReturnToLeftMedia)
            editingMedia != null && liveMediaId != null && editingMedia.id != liveMediaId ->
                JumpButton(R.string.editor_go_to_wallpaper, Icons.Default.Wallpaper, onSelectCurrentLiveMedia)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { sz ->
                containerWidthPx = sz.width.coerceAtLeast(1)
                containerHeightPx = sz.height.coerceAtLeast(1)
            },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
        ) {
            EditorHeader(
                albumName = albumName,
                position = currentIndex + 1,
                total = queue.size,
                media = editingMedia,
                onlyUnframed = onlyUnframed,
                onBack = onBack,
                onOpenMediaPicker = { showMediaPicker = true },
                onToggleFavorite = onToggleFavorite,
                onOnlyUnframedChanged = onOnlyUnframedChanged,
            )

            if (!isFloatingPip) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    NeighborButton(forward = false, isVisible = hasNeighbor, onClick = { onGoToNeighbor(false) })
                    BoxWithConstraints(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (!isFullscreenPreview) {
                            val phoneHeight = minOf(maxHeight, maxWidth / screenAspect)
                            Box {
                                preview(
                                    if (showsCropHandles) Modifier.fillMaxSize() else Modifier.height(phoneHeight),
                                    showsCropHandles,
                                )
                                if (!showsCropHandles) {
                                    FilledTonalIconButton(
                                        onClick = { isFullscreenPreview = true },
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(8.dp)
                                            .size(44.dp),
                                    ) {
                                        Icon(
                                            Icons.Default.OpenInFull,
                                            contentDescription = stringResource(R.string.cd_framing_expand_fullscreen),
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    NeighborButton(forward = true, isVisible = hasNeighbor, onClick = { onGoToNeighbor(true) })
                }
                // Always the same height, so that the preview does not move when the button comes and goes
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                ) {
                    SaveStateLabel(
                        media = editingMedia,
                        isSaving = isSaving,
                        hasEdits = undoCount > 0,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    jumpButton()
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    NeighborButton(false, hasNeighbor, height = 48.dp, onClick = { onGoToNeighbor(false) })
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        SaveStateLabel(media = editingMedia, isSaving = isSaving, hasEdits = undoCount > 0)
                        jumpButton()
                    }
                    NeighborButton(true, hasNeighbor, height = 48.dp, onClick = { onGoToNeighbor(true) })
                }
            }

            // One scroll position per tab
            key(tab) {
                Column(
                    modifier = Modifier
                        .then(
                            when {
                                isFloatingPip -> Modifier.weight(1f)
                                tab == EditorTab.MORE -> Modifier.height(MORE_CONTROLS_HEIGHT)
                                else -> Modifier.height(CONTROLS_HEIGHT)
                            },
                        )
                        .fillMaxWidth()
                        .onPlaced { controlsBottomPx = (it.positionInParent().y + it.size.height).roundToInt() }
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                ) {
                    when (tab) {
                        EditorTab.FRAMING -> FramingControls(
                            framing = framing,
                            surfaceW = surfaceW,
                            surfaceH = surfaceH,
                            mediaLogicalW = mediaLogicalW,
                            mediaLogicalH = mediaLogicalH,
                            enabled = editingMedia != null,
                            isBackdropOpen = isBackdropOpen,
                            isEyedropperActive = isEyedropperActive,
                            onBackdropOpenChanged = { isBackdropOpen = it },
                            onEyedropperActiveChanged = { isEyedropperActive = it },
                            onSnapPulse = { fb ->
                                snapFeedback = fb
                                snapPulseCounter++
                            },
                            onChange = { updated, isContinuous -> applyFramingWithBounds(updated, isContinuous) },
                        )

                        EditorTab.EFFECTS -> EffectControls(
                            filters = filters,
                            enabled = editingMedia != null,
                            onChange = onUpdateDraftFilters,
                        )

                        EditorTab.CROP -> CropControls(
                            framing = framing,
                            enabled = editingMedia != null,
                            previewWithEffects = cropPreviewWithEffects,
                            onPreviewWithEffectsChanged = { cropPreviewWithEffects = it },
                            onChange = { updated, isContinuous -> applyFramingWithBounds(updated, isContinuous) },
                        )

                        EditorTab.MORE -> MoreControls(
                            albumName = albumName,
                            media = editingMedia,
                            isLiveMedia = editingMedia != null && editingMedia.id == liveMediaId,
                            framing = framing,
                            settings = settings,
                            videoDurationMs = videoDurationMs,
                            isFloatingPreview = isFloatingPip,
                            parallaxTestOffset = parallaxTestOffset,
                            onChange = { updated, isContinuous -> applyFramingWithBounds(updated, isContinuous) },
                            onScrubVideoTo = { scrubVideoPositionMs = it },
                            onScrubFinished = { resumeAtMs ->
                                scrubVideoPositionMs = null
                                seekOnResumeMs = resumeAtMs
                                seekOnResumeNonce++
                            },
                            onParallaxTestOffsetChanged = { parallaxTestOffset = it },
                            onFloatingPreviewChanged = { isFloatingPreviewChosen = it },
                            onTransitionModeSelected = onTransitionModeSelected,
                            onTransitionDurationChanged = onTransitionDurationChanged,
                            onSelectCurrentLiveMedia = onSelectCurrentLiveMedia,
                            onStartFromThisWallpaper = {
                                performConfirmHaptic()
                                onStartFromThisWallpaper()
                            },
                            onResetMediaOverride = {
                                performConfirmHaptic()
                                onResetMediaOverride()
                            },
                            onApplyToAlbum = { showApplyAlbumDialog = true },
                            onSaveGlobalDefault = {
                                performConfirmHaptic()
                                onSaveGlobalDefault()
                            },
                            onResetAll = {
                                performConfirmHaptic()
                                onResetAll()
                            },
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                EditorActionButton(
                    label = stringResource(R.string.action_undo),
                    icon = Icons.AutoMirrored.Filled.Undo,
                    enabled = undoCount > 0,
                    onClick = onUndoLastEdit,
                )
                EditorActionButton(
                    label = stringResource(R.string.action_redo),
                    icon = Icons.AutoMirrored.Filled.Redo,
                    enabled = redoCount > 0,
                    onClick = onRedoLastEdit,
                )
                EditorActionButton(
                    label = stringResource(R.string.editor_copy),
                    icon = Icons.Default.ContentCopy,
                    enabled = editingMedia != null && albumMedia.size > 1,
                    onClick = { showCopySheet = true },
                )
            }

            EditorTabBar(selected = tab, onSelect = { tab = it })
        }

        // Draggable Floating PiP Preview Window
        if (isFloatingPip && !isFullscreenPreview) {
            val maxX = (containerWidthPx - pipWidthPx).coerceAtLeast(0).toFloat()
            val maxY = (containerHeightPx - pipHeightPx).coerceAtLeast(0).toFloat()
            val marginPx = with(density) { 12.dp.toPx() }
            val clampedX = (if (isPipDragged) pipOffsetX else maxX - marginPx).coerceIn(0f, maxX)
            val clampedY = (if (isPipDragged) pipOffsetY else (controlsBottomPx - pipHeightPx).toFloat())
                .coerceIn(0f, maxY)
            val latestPipPosition by rememberUpdatedState(Offset(clampedX, clampedY))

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
                            .pointerInput(maxX, maxY) {
                                detectDragGestures(
                                    onDragStart = {
                                        pipOffsetX = latestPipPosition.x
                                        pipOffsetY = latestPipPosition.y
                                        isPipDragged = true
                                    },
                                ) { change, dragAmount ->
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
                            onClick = { isFloatingPreviewChosen = false },
                            modifier = Modifier.size(24.dp),
                        ) {
                            Icon(
                                Icons.Default.PushPin,
                                contentDescription = stringResource(R.string.cd_framing_pin_top),
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }

                    preview(Modifier.height(previewSize.pipHeightDp.dp), false)
                }
            }
        }

        // Fullscreen interactive framing canvas for comfortable two-finger pinch-to-zoom, pan & rotate
        if (isFullscreenPreview) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.94f))
                    .navigationBarsPadding()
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
                                    // The background is black in every theme
                                    colors = AssistChipDefaults.assistChipColors(
                                        labelColor = Color.White,
                                        leadingIconContentColor = Color.White,
                                    ),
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
                                colors = FilterChipDefaults.filterChipColors(
                                    labelColor = Color.White,
                                    iconColor = Color.White,
                                ),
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
                        preview(Modifier.fillMaxHeight(), false)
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
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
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

    if (showCopySheet && editingMedia != null) {
        CopySettingsSheet(
            media = albumMedia,
            currentMediaId = editingMedia.id,
            previousMediaId = previousMediaId,
            onDismiss = { showCopySheet = false },
            onCopyFrom = { source ->
                performConfirmHaptic()
                onCopySettingsFrom(source)
                showCopySheet = false
            },
            onCopyTo = { ids ->
                performConfirmHaptic()
                onCopySettingsTo(ids)
                showCopySheet = false
            },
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
private fun EditorHeader(
    albumName: String,
    position: Int,
    total: Int,
    media: MediaItemEntity?,
    onlyUnframed: Boolean,
    onBack: () -> Unit,
    onOpenMediaPicker: () -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onOnlyUnframedChanged: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BackButton(onBack)
        // Tapping the title opens the grid of the album
        Column(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(10.dp))
                .clickable(
                    onClickLabel = stringResource(R.string.media_picker_title),
                    onClick = onOpenMediaPicker,
                )
                .padding(horizontal = 4.dp, vertical = 4.dp),
        ) {
            Text(
                text = albumName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (position > 0) {
                val numbers = NumberFormat.getIntegerInstance()
                Text(
                    text = stringResource(R.string.editor_position, numbers.format(position), numbers.format(total)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (media != null) {
            FavoriteStarIconButton(isFavorite = media.isFavorite, onClick = { onToggleFavorite(media.id) })
        }
        Spacer(modifier = Modifier.width(4.dp))
        FilterChip(
            selected = onlyUnframed,
            onClick = { onOnlyUnframedChanged(!onlyUnframed) },
            label = { Text(stringResource(R.string.editor_only_unframed), maxLines = 1) },
        )
    }
}

@Composable
private fun NeighborButton(
    forward: Boolean,
    isVisible: Boolean,
    onClick: () -> Unit,
    height: Dp = 120.dp,
) {
    // The room is kept, so that the preview stays centered
    if (!isVisible) {
        Spacer(modifier = Modifier.width(56.dp))
        return
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.size(width = 56.dp, height = height),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                if (forward) Icons.AutoMirrored.Filled.KeyboardArrowRight else Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                contentDescription = stringResource(
                    if (forward) R.string.cd_editor_next_photo else R.string.cd_editor_previous_photo,
                ),
                modifier = Modifier.size(32.dp),
            )
        }
    }
}

@Composable
private fun SaveStateLabel(
    media: MediaItemEntity?,
    isSaving: Boolean,
    hasEdits: Boolean,
    modifier: Modifier = Modifier,
) {
    Text(
        text = stringResource(
            when {
                media == null -> R.string.framing_no_media_short
                isSaving -> R.string.editor_state_saving
                !EditorNavigation.isFramed(media) -> R.string.editor_state_unframed
                hasEdits -> R.string.editor_state_saved
                else -> R.string.editor_state_framed
            },
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = modifier,
    )
}

/** Leads to the current wallpaper, or back from it. */
@Composable
private fun JumpButton(@StringRes labelRes: Int, icon: ImageVector, onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 12.dp),
        modifier = Modifier.height(34.dp),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(stringResource(labelRes), style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}

@Composable
private fun RowScope.EditorActionButton(
    label: String,
    icon: ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        contentPadding = PaddingValues(horizontal = 8.dp),
        modifier = Modifier
            .weight(1f)
            .height(46.dp),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun EditorTabBar(selected: EditorTab, onSelect: (EditorTab) -> Unit) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 8.dp),
    ) {
        Row(modifier = Modifier.padding(4.dp)) {
            EditorTab.entries.forEach { tab ->
                val isSelected = tab == selected
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                        )
                        .selectable(selected = isSelected, role = Role.Tab, onClick = { onSelect(tab) })
                        .padding(vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Icon(tab.icon, contentDescription = null, modifier = Modifier.size(22.dp))
                    Text(
                        text = stringResource(tab.labelRes),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** One setting on one line. Once changed, its value becomes the button that resets it. */
@Composable
private fun AdjustmentRow(
    label: String,
    valueText: String,
    value: Float,
    neutral: Float,
    range: ClosedFloatingPointRange<Float>,
    step: Float,
    enabled: Boolean,
    onStep: (Float) -> Unit,
    onSlide: (Float) -> Unit,
    onReset: () -> Unit,
) {
    val isModified = abs(value - neutral) > step / 100f

    fun stepped(direction: Int): Float =
        (((value / step).roundToInt() + direction) * step).coerceIn(range.start, range.endInclusive)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(ROW_HEIGHT),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(LABEL_WIDTH),
        )
        IconButton(
            onClick = { onStep(stepped(-1)) },
            enabled = enabled && value > range.start + step / 100f,
            modifier = Modifier.size(38.dp),
        ) {
            Icon(
                Icons.Default.Remove,
                contentDescription = stringResource(R.string.cd_editor_decrease, label),
                modifier = Modifier.size(18.dp),
            )
        }
        ShortSlider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onSlide,
            valueRange = range,
            enabled = enabled,
            modifier = Modifier
                .weight(1f)
                .semantics { contentDescription = label },
        )
        IconButton(
            onClick = { onStep(stepped(1)) },
            enabled = enabled && value < range.endInclusive - step / 100f,
            modifier = Modifier.size(38.dp),
        ) {
            Icon(
                Icons.Default.Add,
                contentDescription = stringResource(R.string.cd_editor_increase, label),
                modifier = Modifier.size(18.dp),
            )
        }
        Box(modifier = Modifier.width(80.dp), contentAlignment = Alignment.Center) {
            if (isModified) {
                Row(
                    modifier = Modifier
                        .height(36.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                        .clickable(
                            enabled = enabled,
                            onClickLabel = stringResource(R.string.cd_framing_reset_param, label),
                            role = Role.Button,
                            onClick = onReset,
                        )
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = valueText,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Icon(
                        Icons.Default.RestartAlt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(14.dp),
                    )
                }
            } else {
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun percentText(value: Float): String =
    stringResource(R.string.format_percent, (value * 100f).roundToInt())

@Composable
private fun FramingControls(
    framing: FramingConfig,
    surfaceW: Int,
    surfaceH: Int,
    mediaLogicalW: Int,
    mediaLogicalH: Int,
    enabled: Boolean,
    isBackdropOpen: Boolean,
    isEyedropperActive: Boolean,
    onBackdropOpenChanged: (Boolean) -> Unit,
    onEyedropperActiveChanged: (Boolean) -> Unit,
    onSnapPulse: (SnapFeedback) -> Unit,
    onChange: (FramingConfig, Boolean) -> Unit,
) {
    val bounds = remember(framing, surfaceW, surfaceH, mediaLogicalW, mediaLogicalH) {
        FramingBoundsMath.computeOffsetBounds(
            framing = framing,
            surfaceWidth = surfaceW,
            surfaceHeight = surfaceH,
            logicalMediaWidth = mediaLogicalW,
            logicalMediaHeight = mediaLogicalH,
        )
    }
    val limitX = if (framing.constrainToBounds) bounds.maxOffsetX.coerceAtLeast(0.01f) else 1.5f
    val limitY = if (framing.constrainToBounds) bounds.maxOffsetY.coerceAtLeast(0.01f) else 1.5f
    val scope = rememberCoroutineScope()
    val backdropPosition = remember { BringIntoViewRequester() }

    ChoiceRow(
        label = null,
        options = listOf(
            FitMode.CROP to R.string.framing_fit_crop,
            FitMode.FIT to R.string.framing_fit_fit,
            FitMode.STRETCH to R.string.framing_fit_stretch,
        ),
        selected = framing.fitMode,
        enabled = enabled,
        onSelect = { onChange(framing.copy(fitMode = it), false) },
    )

    AdjustmentRow(
        label = stringResource(R.string.framing_zoom_label),
        valueText = stringResource(
            R.string.framing_zoom_value,
            String.format(Locale.getDefault(), "%.2f", framing.zoom),
        ),
        value = framing.zoom,
        neutral = 1f,
        range = 0.25f..5f,
        step = 0.01f,
        enabled = enabled,
        onStep = { onChange(framing.copy(zoom = it), false) },
        onSlide = { onChange(framing.copy(zoom = FramingBoundsMath.snapZoom(it)), true) },
        onReset = { onChange(framing.copy(zoom = 1f), false) },
    )
    AdjustmentRow(
        label = stringResource(R.string.framing_offset_x_label),
        valueText = percentText(framing.offsetX),
        value = framing.offsetX,
        neutral = 0f,
        range = -limitX..limitX,
        step = 0.01f,
        enabled = enabled && (!framing.constrainToBounds || bounds.maxOffsetX > 0.005f),
        onStep = {
            if (it == 0f) onSnapPulse(SnapFeedback(snappedX = true))
            onChange(framing.copy(offsetX = it), false)
        },
        onSlide = { raw ->
            val (snapped, didSnap) = FramingBoundsMath.snapOffsetX(raw)
            if (didSnap) onSnapPulse(SnapFeedback(snappedX = true))
            onChange(framing.copy(offsetX = snapped), true)
        },
        onReset = { onChange(framing.copy(offsetX = 0f), false) },
    )
    AdjustmentRow(
        label = stringResource(R.string.framing_offset_y_label),
        valueText = percentText(framing.offsetY),
        value = framing.offsetY,
        neutral = 0f,
        range = -limitY..limitY,
        step = 0.01f,
        enabled = enabled && (!framing.constrainToBounds || bounds.maxOffsetY > 0.005f),
        onStep = {
            if (it == 0f) onSnapPulse(SnapFeedback(snappedY = true))
            onChange(framing.copy(offsetY = it), false)
        },
        onSlide = { raw ->
            val (snapped, didSnap) = FramingBoundsMath.snapOffsetY(raw)
            if (didSnap) onSnapPulse(SnapFeedback(snappedY = true))
            onChange(framing.copy(offsetY = snapped), true)
        },
        onReset = { onChange(framing.copy(offsetY = 0f), false) },
    )
    ChoiceRow(
        label = stringResource(R.string.framing_bounds_label),
        options = listOf(
            false to R.string.framing_bounds_free,
            true to R.string.framing_bounds_constrained,
        ),
        selected = framing.constrainToBounds,
        enabled = enabled,
        onSelect = { onChange(framing.copy(constrainToBounds = it), false) },
    )

    fun openBackdrop() {
        onBackdropOpenChanged(true)
        scope.launch {
            // Once the settings just opened are laid out
            repeat(2) { withFrameNanos {} }
            backdropPosition.bringIntoView()
        }
    }
    Column(modifier = Modifier.bringIntoViewRequester(backdropPosition)) {
        ChoiceRow(
            label = stringResource(R.string.framing_backdrop_label),
            options = listOf(
                BackdropMode.SOLID_COLOR to R.string.backdrop_mode_solid,
                BackdropMode.AMBIENT_BLUR to R.string.backdrop_mode_ambient_blur,
            ),
            selected = framing.backdropMode,
            enabled = enabled,
            onSelect = {
                if (it != framing.backdropMode) onChange(framing.copy(backdropMode = it), false)
                openBackdrop()
            },
        ) {
            IconButton(
                onClick = { if (isBackdropOpen) onBackdropOpenChanged(false) else openBackdrop() },
                enabled = enabled,
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    if (isBackdropOpen) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = stringResource(
                        if (isBackdropOpen) R.string.cd_backdrop_close else R.string.cd_backdrop_open,
                    ),
                )
            }
        }
        if (isBackdropOpen) {
            Column(
                modifier = Modifier.padding(top = 6.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                BackdropControlsSection(
                    framing = framing,
                    canUseEyedropper = enabled,
                    isEyedropperActive = isEyedropperActive,
                    onToggleEyedropper = { onEyedropperActiveChanged(!isEyedropperActive) },
                    onCancelEyedropper = { onEyedropperActiveChanged(false) },
                    onChange = onChange,
                )
                HorizontalDivider()
            }
        }
    }

    fun rotated(degrees: Float) = framing.copy(
        rotationDegrees = degrees,
        // Refit as soon as the photo leaves 0°
        fitAfterRotation = framing.fitAfterRotation || (abs(framing.rotationDegrees) < 0.01f && abs(degrees) > 0.01f),
    )
    AdjustmentRow(
        label = stringResource(R.string.framing_angle_label),
        valueText = stringResource(R.string.framing_degrees_value, framing.rotationDegrees.roundToInt()),
        value = framing.rotationDegrees,
        neutral = 0f,
        range = -180f..180f,
        step = 1f,
        enabled = enabled,
        onStep = { onChange(rotated(it), false) },
        onSlide = { onChange(rotated(FramingBoundsMath.snapRotation(it).first), true) },
        onReset = { onChange(framing.copy(rotationDegrees = 0f, fitAfterRotation = false), false) },
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ToggleButton(
            label = stringResource(R.string.editor_rotate_90),
            icon = Icons.AutoMirrored.Filled.RotateRight,
            description = stringResource(R.string.cd_editor_rotate),
            isOn = false,
            enabled = enabled,
            onClick = { onChange(FramingBoundsMath.rotateQuarterTurn(framing), false) },
        )
        ToggleButton(
            label = stringResource(R.string.editor_mirror),
            icon = Icons.Default.Flip,
            description = stringResource(R.string.cd_editor_mirror_horizontal),
            isOn = FramingBoundsMath.isMirroredOnScreen(framing, horizontal = true),
            enabled = enabled,
            onClick = { onChange(FramingBoundsMath.toggleMirrorOnScreen(framing, horizontal = true), false) },
        )
        ToggleButton(
            label = stringResource(R.string.editor_mirror),
            icon = Icons.Default.Flip,
            iconRotation = 90f,
            description = stringResource(R.string.cd_editor_mirror_vertical),
            isOn = FramingBoundsMath.isMirroredOnScreen(framing, horizontal = false),
            enabled = enabled,
            onClick = { onChange(FramingBoundsMath.toggleMirrorOnScreen(framing, horizontal = false), false) },
        )
    }
    if (abs(framing.rotationDegrees) > 0.1f) {
        SwitchRow(
            title = stringResource(R.string.framing_fit_after_rotation),
            description = null,
            isChecked = framing.fitAfterRotation,
            onCheckedChange = { onChange(framing.copy(fitAfterRotation = it), false) },
        )
    }
    Spacer(modifier = Modifier.height(8.dp))
}

/** A few exclusive choices on one line, as high as an [AdjustmentRow]. */
@Composable
private fun <T> ChoiceRow(
    label: String?,
    options: List<Pair<T, Int>>,
    selected: T,
    enabled: Boolean,
    onSelect: (T) -> Unit,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(ROW_HEIGHT),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (label != null) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(min = 80.dp).padding(end = 4.dp),
            )
        }
        Row(
            modifier = Modifier
                .weight(1f)
                .height(38.dp)
                .clip(RoundedCornerShape(19.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .selectableGroup(),
        ) {
            options.forEach { (value, labelRes) ->
                val isSelected = value == selected
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(19.dp))
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                        )
                        .selectable(
                            selected = isSelected,
                            enabled = enabled,
                            role = Role.RadioButton,
                            onClick = { onSelect(value) },
                        )
                        .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(labelRes),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        trailing()
    }
}

@Composable
private fun RowScope.ToggleButton(
    label: String,
    icon: ImageVector,
    description: String,
    isOn: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    iconRotation: Float = 0f,
) {
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        contentPadding = PaddingValues(horizontal = 8.dp),
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = if (isOn) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
            contentColor = if (isOn) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurface
            },
        ),
        modifier = Modifier
            .weight(1f)
            .height(42.dp),
    ) {
        Icon(
            icon,
            contentDescription = description,
            modifier = Modifier
                .size(18.dp)
                .rotate(iconRotation),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(label, maxLines = 1)
    }
}

@Composable
private fun EffectControls(
    filters: FilterConfig,
    enabled: Boolean,
    onChange: (FilterConfig, Boolean) -> Unit,
) {
    @Composable
    fun effect(labelRes: Int, value: Float, neutral: Float, range: ClosedFloatingPointRange<Float>, with: (Float) -> FilterConfig) {
        AdjustmentRow(
            label = stringResource(labelRes),
            valueText = percentText(value),
            value = value,
            neutral = neutral,
            range = range,
            step = 0.01f,
            enabled = enabled,
            onStep = { onChange(with(it), false) },
            onSlide = { onChange(with(it), true) },
            onReset = { onChange(with(neutral), false) },
        )
    }

    effect(R.string.filter_brightness_label, filters.brightness, 0f, -0.5f..0.5f) { filters.copy(brightness = it) }
    effect(R.string.filter_contrast_label, filters.contrast, 1f, 0.5f..2f) { filters.copy(contrast = it) }
    effect(R.string.filter_saturation_label, filters.saturation, 1f, 0f..2f) { filters.copy(saturation = it) }
    effect(R.string.filter_blur_label, filters.blurStrength, 0f, 0f..1f) { filters.copy(blurStrength = it) }
    effect(R.string.filter_vignette_label, filters.vignetteStrength, 0f, 0f..1f) { filters.copy(vignetteStrength = it) }
}

@Composable
private fun CropControls(
    framing: FramingConfig,
    enabled: Boolean,
    previewWithEffects: Boolean,
    onPreviewWithEffectsChanged: (Boolean) -> Unit,
    onChange: (FramingConfig, Boolean) -> Unit,
) {
    val crop = FramingBoundsMath.sanitizeCrop(framing)

    @Composable
    fun edge(labelRes: Int, value: Float, opposite: Float, with: (Float) -> FramingConfig) {
        val max = (FramingBoundsMath.MAX_CROP_MARGIN - opposite).coerceAtLeast(0.01f)
        AdjustmentRow(
            label = stringResource(labelRes),
            valueText = percentText(value),
            value = value,
            neutral = 0f,
            range = 0f..max,
            step = 0.01f,
            enabled = enabled,
            onStep = { onChange(with(it), false) },
            onSlide = { onChange(with(it), true) },
            onReset = { onChange(with(0f), false) },
        )
    }

    edge(R.string.crop_edge_top, crop.top, crop.bottom) { framing.copy(cropTop = it) }
    edge(R.string.crop_edge_bottom, crop.bottom, crop.top) { framing.copy(cropBottom = it) }
    edge(R.string.crop_edge_left, crop.left, crop.right) { framing.copy(cropLeft = it) }
    edge(R.string.crop_edge_right, crop.right, crop.left) { framing.copy(cropRight = it) }
    FilterChip(
        selected = previewWithEffects,
        onClick = { onPreviewWithEffectsChanged(!previewWithEffects) },
        label = { Text(stringResource(R.string.crop_show_result)) },
        leadingIcon = if (previewWithEffects) {
            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
        } else {
            null
        },
    )
}

/** Everything that is not part of the daily routine, one closed section per subject. */
@Composable
private fun MoreControls(
    albumName: String,
    media: MediaItemEntity?,
    isLiveMedia: Boolean,
    framing: FramingConfig,
    settings: AppSettings,
    videoDurationMs: Long,
    isFloatingPreview: Boolean,
    parallaxTestOffset: Float,
    onChange: (FramingConfig, Boolean) -> Unit,
    onScrubVideoTo: (Long) -> Unit,
    onScrubFinished: (Long) -> Unit,
    onParallaxTestOffsetChanged: (Float) -> Unit,
    onFloatingPreviewChanged: (Boolean) -> Unit,
    onTransitionModeSelected: (TransitionMode) -> Unit,
    onTransitionDurationChanged: (Int) -> Unit,
    onSelectCurrentLiveMedia: () -> Unit,
    onStartFromThisWallpaper: () -> Unit,
    onResetMediaOverride: () -> Unit,
    onApplyToAlbum: () -> Unit,
    onSaveGlobalDefault: () -> Unit,
    onResetAll: () -> Unit,
) {
    if (media?.mediaType == MediaType.VIDEO && videoDurationMs > 500L) {
        VideoTrimSection(
            framing = framing,
            durationMs = videoDurationMs,
            onScrubVideoTo = onScrubVideoTo,
            onScrubFinished = onScrubFinished,
            onChange = onChange,
        )
        HorizontalDivider()
    }

    MoreSection(R.string.more_this_photo) {
        Button(onClick = onStartFromThisWallpaper, enabled = media != null, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.PlayCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                stringResource(R.string.framing_start_from_wallpaper),
                maxLines = 2,
                textAlign = TextAlign.Center,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!isLiveMedia) {
            OutlinedButton(onClick = onSelectCurrentLiveMedia, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.more_edit_current_wallpaper))
            }
        }
        if (media?.framingOverrideJson != null || media?.filterOverrideJson != null) {
            OutlinedButton(onClick = onResetMediaOverride, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.framing_remove_customization))
            }
        }
    }

    MoreSection(R.string.more_whole_album) {
        OutlinedButton(onClick = onApplyToAlbum, enabled = media != null, modifier = Modifier.fillMaxWidth()) {
            Text(
                stringResource(R.string.framing_apply_to_album, albumName),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        OutlinedButton(onClick = onSaveGlobalDefault, enabled = media != null, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.framing_set_global_default))
        }
    }

    SwitchRow(
        title = stringResource(R.string.framing_parallax_title),
        description = stringResource(R.string.framing_parallax_desc),
        isChecked = framing.parallaxEnabled,
        onCheckedChange = { onChange(framing.copy(parallaxEnabled = it), false) },
    )
    if (framing.parallaxEnabled) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.framing_parallax_page_start), style = MaterialTheme.typography.labelSmall)
            ShortSlider(
                value = parallaxTestOffset,
                onValueChange = onParallaxTestOffsetChanged,
                modifier = Modifier.weight(1f),
            )
            Text(stringResource(R.string.framing_parallax_page_end), style = MaterialTheme.typography.labelSmall)
        }
    }

    MoreSection(R.string.framing_tab_transitions) {
        TransitionsControlsSection(
            settings = settings,
            onTransitionModeSelected = onTransitionModeSelected,
            onTransitionDurationChanged = onTransitionDurationChanged,
        )
    }

    SwitchRow(
        title = stringResource(R.string.more_floating_preview),
        description = null,
        isChecked = isFloatingPreview,
        onCheckedChange = onFloatingPreviewChanged,
    )

    // At the very end, far from the buttons used all the time
    HorizontalDivider(modifier = Modifier.padding(top = 20.dp, bottom = 8.dp))
    TextButton(
        onClick = onResetAll,
        enabled = media != null,
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
    ) {
        Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(stringResource(R.string.more_reset_all))
    }
    Spacer(modifier = Modifier.height(if (isFloatingPreview) 240.dp else 12.dp))
}

@Composable
private fun MoreSection(titleRes: Int, content: @Composable ColumnScope.() -> Unit) {
    var isOpen by rememberSaveable(titleRes) { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable { isOpen = !isOpen }
                .heightIn(min = 52.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(titleRes),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            Icon(
                if (isOpen) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = stringResource(if (isOpen) R.string.cd_collapse else R.string.cd_expand),
            )
        }
        AnimatedVisibility(visible = isOpen) {
            Column(
                modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                content = content,
            )
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    description: String?,
    isChecked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = isChecked, role = Role.Switch, onValueChange = onCheckedChange)
            .heightIn(min = 52.dp)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            if (description != null) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(checked = isChecked, onCheckedChange = null)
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
internal fun TransitionsControlsSection(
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
        ShortSlider(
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
private fun BackdropControlsSection(
    framing: FramingConfig,
    canUseEyedropper: Boolean,
    isEyedropperActive: Boolean,
    onToggleEyedropper: () -> Unit,
    onCancelEyedropper: () -> Unit,
    onChange: (FramingConfig, Boolean) -> Unit,
) {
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
    Text(
        text = stringResource(R.string.backdrop_intro),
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
        ShortSlider(
            value = value.toFloat(),
            onValueChange = { onChange(it.roundToInt().coerceIn(0, 255)) },
            valueRange = 0f..255f,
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
        ShortSlider(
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
private fun InteractiveCropOverlay(
    framing: FramingConfig,
    mediaLogicalW: Int,
    mediaLogicalH: Int,
    onCropChange: (FramingConfig, Boolean) -> Unit,
) {
    val latestFraming by rememberUpdatedState(framing)
    val latestMediaW by rememberUpdatedState(mediaLogicalW)
    val latestMediaH by rememberUpdatedState(mediaLogicalH)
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
