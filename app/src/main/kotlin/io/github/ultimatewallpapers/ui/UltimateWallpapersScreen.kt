// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers.ui

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.selection.selectable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ultimatewallpapers.BuildConfig
import io.github.ultimatewallpapers.R
import io.github.ultimatewallpapers.data.db.AlbumSourceEntity
import io.github.ultimatewallpapers.data.db.AlbumSummary
import io.github.ultimatewallpapers.data.db.MediaItemEntity
import io.github.ultimatewallpapers.data.model.AppColorPalette
import io.github.ultimatewallpapers.data.model.AppSettings
import io.github.ultimatewallpapers.data.model.AppThemeMode
import io.github.ultimatewallpapers.data.model.LockScreenRotationMode
import io.github.ultimatewallpapers.data.model.LongVideoBehavior
import io.github.ultimatewallpapers.data.model.MAX_FAVORITE_WEIGHT
import io.github.ultimatewallpapers.data.model.MIN_FAVORITE_WEIGHT
import io.github.ultimatewallpapers.data.model.MediaType
import io.github.ultimatewallpapers.data.model.SourceType
import io.github.ultimatewallpapers.ui.framing.FramingEditorTab
import io.github.ultimatewallpapers.ui.framing.LivePeekOverlay
import io.github.ultimatewallpapers.ui.framing.MediaPickerBottomSheet
import io.github.ultimatewallpapers.ui.framing.MediaThumbnailBox
import io.github.ultimatewallpapers.ui.framing.holdToPeekGesture
import io.github.ultimatewallpapers.ui.theme.previewColorsFor
import io.github.ultimatewallpapers.wallpaper.UltimateWallpaperService
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import io.github.ultimatewallpapers.wallpaper.WallpaperRuntimeStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val BACKUP_OPEN_MIMES = arrayOf(
    "application/json",
    "text/plain",
    "application/octet-stream",
    "*/*",
)

private val SUPPORTED_PICKER_MIMES = arrayOf(
    "image/jpeg",
    "image/png",
    "image/heic",
    "image/heif",
    "image/avif",
    "video/mp4",
    "video/x-matroska",
    "video/webm",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UltimateWallpapersScreen(viewModel: MainViewModel) {
    val context = LocalContext.current
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    val selectedAlbumId by viewModel.selectedAlbumId.collectAsStateWithLifecycle()
    val sources by viewModel.selectedAlbumSources.collectAsStateWithLifecycle()
    val albumMedia by viewModel.selectedAlbumMedia.collectAsStateWithLifecycle()
    val editingMedia by viewModel.editingMedia.collectAsStateWithLifecycle()
    val draftVisualConfig by viewModel.draftVisualConfig.collectAsStateWithLifecycle()
    val hasUnsavedDraftChanges by viewModel.hasUnsavedDraftChanges.collectAsStateWithLifecycle()
    val undoCount by viewModel.undoCount.collectAsStateWithLifecycle()
    val redoCount by viewModel.redoCount.collectAsStateWithLifecycle()
    val queueSnapshot by viewModel.queueSnapshot.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val runtimeStatus by viewModel.runtimeStatus.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val lastSyncSummary by viewModel.lastSyncSummary.collectAsStateWithLifecycle()
    val undoDeletePrompt by viewModel.undoDeletePrompt.collectAsStateWithLifecycle()
    val editProtectedNoticeToken by viewModel.editProtectedNoticeToken.collectAsStateWithLifecycle()
    val actionFeedback by viewModel.actionFeedback.collectAsStateWithLifecycle()
    val persistedReadUris by viewModel.persistedReadUris.collectAsStateWithLifecycle()
    val pendingOverridesCount by viewModel.selectedAlbumPendingOverridesCount.collectAsStateWithLifecycle()
    val pendingImportDocument by viewModel.pendingImportDocument.collectAsStateWithLifecycle()
    val backupFeedback by viewModel.backupFeedback.collectAsStateWithLifecycle()
    val isBackupBusy by viewModel.isBackupBusy.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableIntStateOf(0) }
    val tabBackStack = remember { mutableStateListOf<Int>() }
    var showCreateAlbumDialog by remember { mutableStateOf(false) }
    var showRenameAlbumDialog by remember { mutableStateOf(false) }
    var showDeleteAlbumDialog by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var browsingFolderSource by remember { mutableStateOf<AlbumSourceEntity?>(null) }
    var albumTabPeekMedia by remember { mutableStateOf<MediaItemEntity?>(null) }
    var reauthorizingSource by remember { mutableStateOf<AlbumSourceEntity?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    val actionUndoLabel = stringResource(R.string.action_undo)
    val editProtectedMessage = stringResource(R.string.snackbar_edit_protected_message)
    val actionRefreshLabel = stringResource(R.string.action_refresh)

    // Floating ~5s Undo Snackbar strictly for deletions (auto-dismissed by ViewModel at 5s)
    LaunchedEffect(undoDeletePrompt?.token, actionUndoLabel) {
        val prompt = undoDeletePrompt
        if (prompt == null) {
            if (editProtectedNoticeToken == null && actionFeedback == null) {
                snackbarHostState.currentSnackbarData?.dismiss()
            }
            return@LaunchedEffect
        }
        snackbarHostState.currentSnackbarData?.dismiss()
        val result = snackbarHostState.showSnackbar(
            message = prompt.message,
            actionLabel = actionUndoLabel,
            duration = SnackbarDuration.Indefinite,
        )
        when (result) {
            SnackbarResult.ActionPerformed -> viewModel.undoPendingDelete()
            SnackbarResult.Dismissed -> {
                if (viewModel.undoDeletePrompt.value?.token == prompt.token) {
                    viewModel.dismissUndoDeletePrompt()
                }
            }
        }
    }

    // Floating ~5s notice when wallpaper changed in background while user was editing
    LaunchedEffect(editProtectedNoticeToken, editProtectedMessage, actionRefreshLabel) {
        val token = editProtectedNoticeToken
        if (token == null) {
            if (undoDeletePrompt == null && actionFeedback == null) {
                snackbarHostState.currentSnackbarData?.dismiss()
            }
            return@LaunchedEffect
        }
        if (undoDeletePrompt != null) {
            return@LaunchedEffect
        }
        snackbarHostState.currentSnackbarData?.dismiss()
        val result = snackbarHostState.showSnackbar(
            message = editProtectedMessage,
            actionLabel = actionRefreshLabel,
            duration = SnackbarDuration.Indefinite,
        )
        when (result) {
            SnackbarResult.ActionPerformed -> viewModel.selectCurrentLiveMediaForEditing()
            SnackbarResult.Dismissed -> {
                if (viewModel.editProtectedNoticeToken.value == token) {
                    viewModel.dismissEditProtectedNotice()
                }
            }
        }
    }

    // Confirmation Snackbar for save/apply/reset actions (never masks delete-undo or edit-protected notices)
    LaunchedEffect(actionFeedback?.token) {
        val feedback = actionFeedback ?: return@LaunchedEffect
        if (undoDeletePrompt != null || editProtectedNoticeToken != null) {
            return@LaunchedEffect
        }
        snackbarHostState.currentSnackbarData?.dismiss()
        snackbarHostState.showSnackbar(
            message = feedback.message,
            duration = SnackbarDuration.Short,
        )
        if (viewModel.actionFeedback.value?.token == feedback.token) {
            viewModel.dismissActionFeedback()
        }
    }

    fun navigateToTab(targetTab: Int, autoLoadLiveWallpaper: Boolean = true) {
        if (targetTab == 1 && autoLoadLiveWallpaper) {
            viewModel.selectCurrentLiveMediaForEditing()
        }
        if (targetTab == currentTab) return
        tabBackStack.remove(targetTab)
        tabBackStack.add(currentTab)
        if (tabBackStack.size > 10) {
            tabBackStack.removeAt(0)
        }
        currentTab = targetTab
    }

    // Back button returns to previous tab (and Albums before exiting the app)
    BackHandler(enabled = tabBackStack.isNotEmpty() || currentTab != 0) {
        val prev = if (tabBackStack.isNotEmpty()) {
            tabBackStack.removeAt(tabBackStack.lastIndex)
        } else {
            0
        }
        if (prev == 1 && !viewModel.hasUnsavedDraftChanges.value && !viewModel.isManuallyPickedMedia.value) {
            viewModel.selectCurrentLiveMediaForEditing()
        }
        currentTab = prev
    }

    // When returning to the app from background while already on Personnalisation,
    // automatically refresh to the current live wallpaper if it changed while away.
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestTab by rememberUpdatedState(currentTab)
    var liveMediaIdAtPause by remember { mutableStateOf<Long?>(null) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    liveMediaIdAtPause = viewModel.runtimeStatus.value.currentMediaId
                }

                Lifecycle.Event.ON_RESUME -> {
                    val liveNow = viewModel.runtimeStatus.value.currentMediaId
                    if (latestTab == 1 && liveNow != null && liveNow != liveMediaIdAtPause) {
                        val isProtectedEditing =
                            viewModel.hasUnsavedDraftChanges.value || viewModel.isManuallyPickedMedia.value
                        if (isProtectedEditing) {
                            viewModel.notifyEditModeProtectedOnResume()
                        } else {
                            viewModel.selectCurrentLiveMediaForEditing()
                        }
                    }
                    viewModel.refreshPersistedReadUris()
                    viewModel.refreshQueueSnapshot()
                }

                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Browser-style auto-hiding bottom navigation bar on scroll down / show on scroll up
    var bottomBarVisible by remember { mutableStateOf(true) }
    var scrollAccumulator by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(currentTab) {
        bottomBarVisible = true
        scrollAccumulator = 0f
    }

    val autoHideNavConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val dy = available.y
                if (dy < -1f) {
                    scrollAccumulator = (scrollAccumulator + dy).coerceAtLeast(-80f)
                    if (scrollAccumulator <= -36f && bottomBarVisible) {
                        bottomBarVisible = false
                        scrollAccumulator = 0f
                    }
                } else if (dy > 1f) {
                    scrollAccumulator = (scrollAccumulator + dy).coerceAtMost(80f)
                    if (scrollAccumulator >= 20f && !bottomBarVisible) {
                        bottomBarVisible = true
                        scrollAccumulator = 0f
                    }
                }
                return Offset.Zero
            }
        }
    }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            viewModel.addFolderToSelectedAlbum(uri)
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.addFilesToSelectedAlbum(uris)
        }
    }

    val reauthFolderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        val src = reauthorizingSource
        reauthorizingSource = null
        if (uri != null && src != null) {
            viewModel.reauthorizeSource(src, uri)
        }
    }

    val reauthFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        val src = reauthorizingSource
        reauthorizingSource = null
        if (uri != null && src != null) {
            viewModel.reauthorizeSource(src, uri)
        }
    }

    val exportFullPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            viewModel.exportFullBackupToUri(uri)
        }
    }

    val exportAlbumPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            viewModel.exportSelectedAlbumToUri(uri)
        }
    }

    val importBackupPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.inspectBackupUriForImport(uri)
        }
    }

    val selectedAlbum = albums.find { it.id == selectedAlbumId } ?: albums.firstOrNull()
    val isSnackbarVisible = snackbarHostState.currentSnackbarData != null

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                AnimatedVisibility(
                    visible = bottomBarVisible,
                    enter = slideInVertically { it } + expandVertically(),
                    exit = slideOutVertically { it } + shrinkVertically(),
                ) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ) {
                        NavigationBarItem(
                            selected = currentTab == 0,
                            onClick = { navigateToTab(0) },
                            icon = { Icon(Icons.Default.PhotoLibrary, contentDescription = null) },
                            label = { Text(stringResource(R.string.nav_albums)) },
                        )
                        NavigationBarItem(
                            selected = currentTab == 1,
                            onClick = { navigateToTab(1, autoLoadLiveWallpaper = true) },
                            icon = { Icon(Icons.Default.Palette, contentDescription = null) },
                            label = { Text(stringResource(R.string.nav_customize)) },
                        )
                        NavigationBarItem(
                            selected = currentTab == 2,
                            onClick = { navigateToTab(2) },
                            icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                            label = { Text(stringResource(R.string.nav_settings)) },
                        )
                    }
                }
            },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(innerPadding)
                    .nestedScroll(autoHideNavConnection),
            ) {
                if (isSyncing || isBackupBusy) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                when (currentTab) {
                    0 -> AlbumsTab(
                        albums = albums,
                        selectedAlbum = selectedAlbum,
                        lockScreenAlbumId = settings.lockScreenAlbumId,
                        sources = sources,
                        persistedReadUris = persistedReadUris,
                        pendingOverridesCount = pendingOverridesCount,
                        albumMedia = albumMedia,
                        runtimeStatus = runtimeStatus,
                        isSyncing = isSyncing || isBackupBusy,
                        lastSyncSummary = lastSyncSummary,
                        onApplyLiveWallpaper = { launchLiveWallpaperPicker(context) },
                        onOpenFramingForCurrent = {
                            navigateToTab(1, autoLoadLiveWallpaper = true)
                        },
                        onOpenQueue = {
                            viewModel.refreshQueueSnapshot()
                            showQueueSheet = true
                        },
                        onSelectAlbum = { viewModel.selectAlbum(it) },
                        onActivateAlbum = { viewModel.activateAlbum(it) },
                        onOpenCreateAlbum = { showCreateAlbumDialog = true },
                        onOpenRenameAlbum = { showRenameAlbumDialog = true },
                        onOpenDeleteAlbum = { showDeleteAlbumDialog = true },
                        onExportSelectedAlbum = {
                            val albumName = selectedAlbum?.name ?: "album"
                            val filename = buildBackupFileName("album_${sanitizeFilenameSegment(albumName)}")
                            runCatching { exportAlbumPicker.launch(filename) }
                                .onFailure {
                                    viewModel.reportSyncNote(context.getString(R.string.error_save_picker_unavailable))
                                }
                        },
                        onAddFolder = {
                            runCatching { folderPicker.launch(null) }
                                .onFailure {
                                    viewModel.reportSyncNote(context.getString(R.string.error_folder_picker_unavailable))
                                }
                        },
                        onAddFiles = {
                            runCatching { filePicker.launch(SUPPORTED_PICKER_MIMES) }
                                .onFailure {
                                    viewModel.reportSyncNote(context.getString(R.string.error_file_picker_unavailable))
                                }
                        },
                        onRefreshAlbum = { viewModel.refreshSelectedAlbum() },
                        onToggleSubfolders = { source, include ->
                            viewModel.toggleIncludeSubfolders(source, include)
                        },
                        onReauthorizeSource = { source ->
                            reauthorizingSource = source
                            if (source.sourceType == SourceType.FOLDER) {
                                val hintUri = runCatching { Uri.parse(source.uri) }.getOrNull()
                                runCatching { reauthFolderPicker.launch(hintUri) }
                                    .onFailure {
                                        reauthorizingSource = null
                                        viewModel.reportSyncNote(
                                            context.getString(R.string.error_folder_picker_unavailable),
                                        )
                                    }
                            } else {
                                runCatching { reauthFilePicker.launch(SUPPORTED_PICKER_MIMES) }
                                    .onFailure {
                                        reauthorizingSource = null
                                        viewModel.reportSyncNote(
                                            context.getString(R.string.error_file_picker_unavailable),
                                        )
                                    }
                            }
                        },
                        onRemoveSource = { viewModel.removeSource(it) },
                        onBrowseFolder = { folder -> browsingFolderSource = folder },
                        onOpenMediaToCustomize = { media ->
                            viewModel.selectMediaForEditing(media)
                            navigateToTab(1, autoLoadLiveWallpaper = false)
                        },
                        onPeekFileStart = { media -> albumTabPeekMedia = media },
                        onPeekFileEnd = { albumTabPeekMedia = null },
                        onPrevious = { viewModel.skipPrevious() },
                        onTogglePause = { viewModel.toggleTimerPaused() },
                        onNext = { viewModel.skipNext() },
                    )

                    1 -> FramingEditorTab(
                        albumName = selectedAlbum?.name ?: stringResource(R.string.album_default_label),
                        albumMedia = albumMedia,
                        editingMedia = editingMedia,
                        liveMediaId = runtimeStatus.currentMediaId,
                        draftConfig = draftVisualConfig,
                        hasUnsavedDraftChanges = hasUnsavedDraftChanges,
                        undoCount = undoCount,
                        redoCount = redoCount,
                        settings = settings,
                        isSnackbarVisible = isSnackbarVisible,
                        onSelectMediaToEdit = { viewModel.selectMediaForEditing(it) },
                        onSelectCurrentLiveMedia = { viewModel.selectCurrentLiveMediaForEditing() },
                        onUpdateDraftFraming = { framing, isContinuous ->
                            viewModel.updateDraftFraming(framing, isContinuous)
                        },
                        onUpdateDraftFilters = { filters, isContinuous ->
                            viewModel.updateDraftFilters(filters, isContinuous)
                        },
                        onUndoLastEdit = { viewModel.undoLastDraftEdit() },
                        onRedoLastEdit = { viewModel.redoLastDraftEdit() },
                        onTransitionModeSelected = { viewModel.setTransitionMode(it) },
                        onTransitionDurationChanged = { viewModel.setTransitionDurationMs(it) },
                        onSaveForMedia = { viewModel.saveDraftForCurrentMedia() },
                        onStartFromThisWallpaper = { viewModel.startFromEditingMediaNow() },
                        onResetMediaOverride = { viewModel.resetCurrentMediaOverride() },
                        onApplyToAlbum = { clearOverrides ->
                            viewModel.applyDraftToSelectedAlbum(clearOverrides)
                        },
                        onSaveGlobalDefault = { viewModel.saveDraftAsGlobalDefault() },
                        onToggleFavorite = { viewModel.toggleMediaFavorite(it) },
                    )

                    2 -> SettingsTab(
                        settings = settings,
                        albums = albums,
                        isBackupBusy = isBackupBusy,
                        onThemeModeSelected = { viewModel.setThemeMode(it) },
                        onUseDynamicColorChanged = { viewModel.setUseDynamicColor(it) },
                        onColorPaletteSelected = { viewModel.setColorPalette(it) },
                        onTimerIntervalSelected = { viewModel.setTimerIntervalSeconds(it) },
                        onFavoriteWeightSelected = { viewModel.setFavoriteWeight(it) },
                        onLongVideoBehaviorSelected = { viewModel.setLongVideoBehavior(it) },
                        onPlayVideoOnLockScreenChanged = { viewModel.setPlayVideoOnLockScreen(it) },
                        onLockScreenAlbumSelected = { viewModel.setLockScreenAlbumId(it) },
                        onLockScreenRotationModeSelected = { viewModel.setLockScreenRotationMode(it) },
                        onReshuffleOnServiceRestartChanged = { viewModel.setReshuffleOnServiceRestart(it) },
                        onSingleTapPauseChanged = { viewModel.setSingleTapPauseVideo(it) },
                        onEdgeHold2xChanged = { viewModel.setEdgeHoldSpeed2x(it) },
                        onDoubleTapChanged = { viewModel.setDoubleTapNext(it) },
                        onTripleTapChanged = { viewModel.setTripleTapPrevious(it) },
                        onExportFullBackup = {
                            val filename = buildBackupFileName("backup")
                            runCatching { exportFullPicker.launch(filename) }
                                .onFailure {
                                    viewModel.reportSyncNote(context.getString(R.string.error_save_picker_unavailable))
                                }
                        },
                        onImportBackup = {
                            runCatching { importBackupPicker.launch(BACKUP_OPEN_MIMES) }
                                .onFailure {
                                    viewModel.reportSyncNote(context.getString(R.string.error_file_picker_unavailable))
                                }
                        },
                        onApplyLiveWallpaper = { launchLiveWallpaperPicker(context) },
                    )
                }
            }
        }

        albumTabPeekMedia?.let { peek ->
            LivePeekOverlay(media = peek)
        }
    }

    if (showQueueSheet) {
        QueueBottomSheet(
            snapshot = queueSnapshot,
            onDismiss = { showQueueSheet = false },
            onJumpToPosition = { pos -> viewModel.jumpToQueuePosition(pos) },
            onPrevious = { viewModel.skipPrevious() },
            onNext = { viewModel.skipNext() },
            onReshuffleUpcoming = { viewModel.reshuffleUpcomingQueue() },
            onToggleFavorite = { viewModel.toggleMediaFavorite(it) },
        )
    }

    browsingFolderSource?.let { folder ->
        val folderMedia = remember(albumMedia, folder.id) {
            albumMedia.filter { it.sourceId == folder.id }
        }
        MediaPickerBottomSheet(
            title = folder.displayName,
            mediaList = folderMedia,
            selectedMediaId = editingMedia?.id,
            onDismiss = { browsingFolderSource = null },
            onPick = { item ->
                browsingFolderSource = null
                viewModel.selectMediaForEditing(item)
                navigateToTab(1, autoLoadLiveWallpaper = false)
            },
            onToggleFavorite = { viewModel.toggleMediaFavorite(it) },
        )
    }

    if (showCreateAlbumDialog) {
        AlbumNameDialog(
            title = stringResource(R.string.dialog_create_album_title),
            initialName = "",
            confirmLabel = stringResource(R.string.dialog_create_album_confirm),
            onDismiss = { showCreateAlbumDialog = false },
            onConfirm = { name ->
                viewModel.createAlbum(name)
                showCreateAlbumDialog = false
            },
        )
    }

    if (showRenameAlbumDialog && selectedAlbum != null) {
        AlbumNameDialog(
            title = stringResource(R.string.dialog_rename_album_title),
            initialName = selectedAlbum.name,
            confirmLabel = stringResource(R.string.dialog_rename_album_confirm),
            onDismiss = { showRenameAlbumDialog = false },
            onConfirm = { newName ->
                viewModel.renameSelectedAlbum(newName)
                showRenameAlbumDialog = false
            },
        )
    }

    if (showDeleteAlbumDialog && selectedAlbum != null) {
        AlertDialog(
            onDismissRequest = { showDeleteAlbumDialog = false },
            title = { Text(stringResource(R.string.dialog_delete_album_title, selectedAlbum.name)) },
            text = {
                Text(
                    text = stringResource(R.string.dialog_delete_album_message),
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteSelectedAlbum()
                        showDeleteAlbumDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAlbumDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    pendingImportDocument?.let { doc ->
        BackupImportConfirmDialog(
            document = doc,
            onDismiss = { viewModel.cancelPendingImport() },
            onConfirm = { importSettings, importAlbums, mode ->
                viewModel.confirmPendingImport(importSettings, importAlbums, mode)
            },
        )
    }

    backupFeedback?.let { feedback ->
        BackupFeedbackDialog(
            state = feedback,
            onDismiss = { viewModel.dismissBackupFeedback() },
            onGoToAlbums = { navigateToTab(0) },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AlbumsTab(
    albums: List<AlbumSummary>,
    selectedAlbum: AlbumSummary?,
    lockScreenAlbumId: Long?,
    sources: List<AlbumSourceEntity>,
    persistedReadUris: Set<String>,
    pendingOverridesCount: Int,
    albumMedia: List<MediaItemEntity>,
    runtimeStatus: WallpaperRuntimeStatus,
    isSyncing: Boolean,
    lastSyncSummary: String?,
    onApplyLiveWallpaper: () -> Unit,
    onOpenFramingForCurrent: () -> Unit,
    onOpenQueue: () -> Unit,
    onSelectAlbum: (Long) -> Unit,
    onActivateAlbum: (Long) -> Unit,
    onOpenCreateAlbum: () -> Unit,
    onOpenRenameAlbum: () -> Unit,
    onOpenDeleteAlbum: () -> Unit,
    onExportSelectedAlbum: () -> Unit,
    onAddFolder: () -> Unit,
    onAddFiles: () -> Unit,
    onRefreshAlbum: () -> Unit,
    onToggleSubfolders: (AlbumSourceEntity, Boolean) -> Unit,
    onReauthorizeSource: (AlbumSourceEntity) -> Unit,
    onRemoveSource: (AlbumSourceEntity) -> Unit,
    onBrowseFolder: (AlbumSourceEntity) -> Unit,
    onOpenMediaToCustomize: (MediaItemEntity) -> Unit,
    onPeekFileStart: (MediaItemEntity) -> Unit,
    onPeekFileEnd: () -> Unit,
    onPrevious: () -> Unit,
    onTogglePause: () -> Unit,
    onNext: () -> Unit,
) {
    val mediaCountBySource = remember(albumMedia) {
        albumMedia.groupingBy { it.sourceId }.eachCount()
    }
    val singleFileMediaBySource = remember(albumMedia) {
        albumMedia.associateBy { it.sourceId }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Spacer(modifier = Modifier.height(6.dp))
            WallpaperStatusCard(
                status = runtimeStatus,
                onApplyLiveWallpaper = onApplyLiveWallpaper,
                onOpenFramingForCurrent = onOpenFramingForCurrent,
                onOpenQueue = onOpenQueue,
                onPrevious = onPrevious,
                onTogglePause = onTogglePause,
                onNext = onNext,
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.albums_section_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                TextButton(onClick = onOpenCreateAlbum) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.albums_new_button))
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(albums, key = { it.id }) { album ->
                    FilterChip(
                        selected = album.id == selectedAlbum?.id,
                        onClick = { onSelectAlbum(album.id) },
                        label = {
                            Text(
                                stringResource(
                                    R.string.albums_chip_label,
                                    album.name,
                                    album.totalMediaCount,
                                ),
                            )
                        },
                        leadingIcon = if (album.isActive) {
                            {
                                Icon(
                                    Icons.Default.CheckCircle,
                                    contentDescription = stringResource(R.string.cd_active_album),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        } else {
                            null
                        },
                        trailingIcon = if (album.id == lockScreenAlbumId) {
                            {
                                Icon(
                                    Icons.Default.Lock,
                                    contentDescription = stringResource(R.string.cd_lockscreen_album),
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        } else {
                            null
                        },
                    )
                }
            }
        }

        if (selectedAlbum != null) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = selectedAlbum.name,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = stringResource(
                                        R.string.albums_stats_summary,
                                        selectedAlbum.photoCount,
                                        selectedAlbum.videoCount,
                                        selectedAlbum.sourceCount,
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = onExportSelectedAlbum, enabled = !isSyncing) {
                                    Icon(
                                        Icons.Default.FileUpload,
                                        contentDescription = stringResource(R.string.cd_export_album),
                                    )
                                }
                                IconButton(onClick = onOpenRenameAlbum, enabled = !isSyncing) {
                                    Icon(
                                        Icons.Default.Edit,
                                        contentDescription = stringResource(R.string.cd_rename_album),
                                    )
                                }
                                if (albums.size > 1) {
                                    IconButton(onClick = onOpenDeleteAlbum, enabled = !isSyncing) {
                                        Icon(
                                            Icons.Default.DeleteOutline,
                                            contentDescription = stringResource(R.string.cd_delete_album),
                                        )
                                    }
                                }
                            }
                        }

                        val isSelectedLockScreenAlbum = selectedAlbum.id == lockScreenAlbumId
                        if (selectedAlbum.isActive || isSelectedLockScreenAlbum) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (selectedAlbum.isActive) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Icon(
                                                Icons.Default.CheckCircle,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Text(
                                                text = stringResource(R.string.albums_active_badge),
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Medium,
                                            )
                                        }
                                    }
                                }
                                if (isSelectedLockScreenAlbum) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.tertiaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Icon(
                                                Icons.Default.Lock,
                                                contentDescription = null,
                                                modifier = Modifier.size(15.dp),
                                            )
                                            Text(
                                                text = stringResource(R.string.albums_lockscreen_badge),
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Medium,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (!selectedAlbum.isActive) {
                            Button(
                                onClick = { onActivateAlbum(selectedAlbum.id) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.albums_activate_button),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (selectedAlbum.isActive) {
                                Button(
                                    onClick = onAddFolder,
                                    enabled = !isSyncing,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp),
                                ) {
                                    Icon(
                                        Icons.Default.CreateNewFolder,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.albums_add_folder), maxLines = 1, softWrap = false)
                                }
                            } else {
                                FilledTonalButton(
                                    onClick = onAddFolder,
                                    enabled = !isSyncing,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp),
                                ) {
                                    Icon(
                                        Icons.Default.CreateNewFolder,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.albums_add_folder), maxLines = 1, softWrap = false)
                                }
                            }
                            FilledTonalButton(
                                onClick = onAddFiles,
                                enabled = !isSyncing,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp),
                            ) {
                                Icon(
                                    Icons.Default.Image,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.albums_add_files), maxLines = 1, softWrap = false)
                            }
                        }

                        OutlinedButton(
                            onClick = onRefreshAlbum,
                            enabled = !isSyncing,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.albums_refresh_button),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        if (pendingOverridesCount > 0) {
                            Text(
                                text = stringResource(R.string.albums_pending_overrides, pendingOverridesCount),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary,
                            )
                        }

                        if (lastSyncSummary != null) {
                            Text(
                                text = lastSyncSummary,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            item {
                Column(
                    modifier = Modifier.padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(R.string.albums_sources_header, sources.size),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (sources.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.albums_sources_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (sources.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        ),
                    ) {
                        Text(
                            text = stringResource(R.string.albums_sources_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            } else {
                items(sources, key = { it.id }) { source ->
                    val count = mediaCountBySource[source.id] ?: 0
                    val singleMedia = if (source.sourceType == SourceType.FILE) {
                        singleFileMediaBySource[source.id]
                    } else {
                        null
                    }
                    val missingPermission = source.uri !in persistedReadUris
                    SourceItemCard(
                        source = source,
                        mediaCount = count,
                        singleFileMedia = singleMedia,
                        missingPermission = missingPermission,
                        enabled = !isSyncing,
                        onToggleSubfolders = { onToggleSubfolders(source, it) },
                        onReauthorize = { onReauthorizeSource(source) },
                        onRemove = { onRemoveSource(source) },
                        onClickFolder = { onBrowseFolder(source) },
                        onTapSingleFile = { media -> onOpenMediaToCustomize(media) },
                        onPeekSingleFileStart = onPeekFileStart,
                        onPeekSingleFileEnd = onPeekFileEnd,
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }
}

@Composable
private fun WallpaperStatusCard(
    status: WallpaperRuntimeStatus,
    onApplyLiveWallpaper: () -> Unit,
    onOpenFramingForCurrent: () -> Unit,
    onOpenQueue: () -> Unit,
    onPrevious: () -> Unit,
    onTogglePause: () -> Unit,
    onNext: () -> Unit,
) {
    val isPaused = status.isEffectivelyPaused

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Default.Wallpaper,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(
                            when {
                                !status.isServiceRunning -> R.string.status_not_applied
                                isPaused -> R.string.status_paused
                                status.isVideoSpeed2x -> R.string.status_active_2x
                                else -> R.string.status_active
                            },
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (status.cycleTotalCount > 0) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ) {
                        Text(
                            text = stringResource(
                                R.string.status_cycle_progress,
                                status.cyclePlayedCount,
                                status.cycleTotalCount,
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            if (status.currentMediaName != null) {
                val typeLabel = when (status.currentMediaType) {
                    MediaType.PHOTO -> stringResource(R.string.media_type_photo)
                    MediaType.VIDEO -> stringResource(R.string.media_type_video)
                    null -> null
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (typeLabel != null) {
                        Text(
                            text = stringResource(R.string.status_media_type_prefix, typeLabel),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                    Text(
                        text = status.currentMediaName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            if (status.isServiceRunning) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilledTonalIconButton(
                        onClick = onPrevious,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            Icons.Default.SkipPrevious,
                            contentDescription = stringResource(R.string.cd_previous),
                        )
                    }
                    Button(
                        onClick = onTogglePause,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                    ) {
                        Icon(
                            if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(if (isPaused) R.string.action_resume else R.string.action_pause),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                    FilledTonalIconButton(
                        onClick = onNext,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(Icons.Default.SkipNext, contentDescription = stringResource(R.string.cd_next))
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilledTonalButton(
                        onClick = onOpenFramingForCurrent,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                    ) {
                        Icon(Icons.Default.Palette, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.action_customize),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    FilledTonalButton(
                        onClick = onOpenQueue,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.QueueMusic,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.action_queue),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            } else {
                Button(
                    onClick = onApplyLiveWallpaper,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Icon(Icons.Default.Wallpaper, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.action_set_live_wallpaper),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                FilledTonalButton(
                    onClick = onOpenQueue,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.QueueMusic,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.action_view_queue),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun SourceItemCard(
    source: AlbumSourceEntity,
    mediaCount: Int,
    singleFileMedia: MediaItemEntity?,
    missingPermission: Boolean,
    enabled: Boolean,
    onToggleSubfolders: (Boolean) -> Unit,
    onReauthorize: () -> Unit,
    onRemove: () -> Unit,
    onClickFolder: () -> Unit,
    onTapSingleFile: (MediaItemEntity) -> Unit,
    onPeekSingleFileStart: (MediaItemEntity) -> Unit,
    onPeekSingleFileEnd: () -> Unit,
) {
    val rowModifier = when {
        missingPermission -> Modifier.clickable(enabled = enabled, onClick = onReauthorize)
        source.sourceType == SourceType.FOLDER -> Modifier.clickable(enabled = enabled, onClick = onClickFolder)
        singleFileMedia != null -> Modifier.holdToPeekGesture(
            key = singleFileMedia.id,
            onTap = { onTapSingleFile(singleFileMedia) },
            onPeekStart = { onPeekSingleFileStart(singleFileMedia) },
            onPeekEnd = onPeekSingleFileEnd,
        )
        else -> Modifier
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .then(rowModifier),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (missingPermission) {
                    Icon(
                        imageVector = Icons.Default.WarningAmber,
                        contentDescription = stringResource(R.string.source_access_required),
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(28.dp),
                    )
                } else if (singleFileMedia != null) {
                    MediaThumbnailBox(media = singleFileMedia, modifier = Modifier.size(44.dp))
                } else {
                    Icon(
                        imageVector = if (source.sourceType == SourceType.FOLDER) {
                            Icons.Default.Folder
                        } else {
                            Icons.Default.Image
                        },
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp),
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = source.displayName,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (missingPermission) {
                            stringResource(R.string.source_access_required)
                        } else if (source.sourceType == SourceType.FOLDER) {
                            val sub = stringResource(
                                if (source.includeSubfolders) {
                                    R.string.source_subfolders_included
                                } else {
                                    R.string.source_root_only
                                },
                            )
                            stringResource(R.string.source_folder_subtitle, mediaCount, sub)
                        } else {
                            stringResource(
                                if (singleFileMedia?.mediaType == MediaType.VIDEO) {
                                    R.string.source_video_hold_hint
                                } else {
                                    R.string.source_photo_hold_hint
                                },
                            )
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (missingPermission) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (!missingPermission && source.sourceType == SourceType.FOLDER) {
                    Icon(
                        Icons.Default.ChevronRight,
                        contentDescription = stringResource(R.string.cd_browse_folder),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            if (missingPermission) {
                Spacer(modifier = Modifier.width(6.dp))
                FilledTonalButton(
                    onClick = onReauthorize,
                    enabled = enabled,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    ),
                ) {
                    Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.action_grant_access), maxLines = 1, softWrap = false)
                }
            } else if (source.sourceType == SourceType.FOLDER) {
                Spacer(modifier = Modifier.width(6.dp))
                Switch(
                    checked = source.includeSubfolders,
                    onCheckedChange = onToggleSubfolders,
                    enabled = enabled,
                )
            }
            IconButton(onClick = onRemove, enabled = enabled) {
                Icon(
                    Icons.Default.DeleteOutline,
                    contentDescription = stringResource(R.string.cd_remove_source),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsTab(
    settings: AppSettings,
    albums: List<AlbumSummary>,
    isBackupBusy: Boolean,
    onThemeModeSelected: (AppThemeMode) -> Unit,
    onUseDynamicColorChanged: (Boolean) -> Unit,
    onColorPaletteSelected: (AppColorPalette) -> Unit,
    onTimerIntervalSelected: (Int) -> Unit,
    onFavoriteWeightSelected: (Int) -> Unit,
    onLongVideoBehaviorSelected: (LongVideoBehavior) -> Unit,
    onPlayVideoOnLockScreenChanged: (Boolean) -> Unit,
    onLockScreenAlbumSelected: (Long?) -> Unit,
    onLockScreenRotationModeSelected: (LockScreenRotationMode) -> Unit,
    onReshuffleOnServiceRestartChanged: (Boolean) -> Unit,
    onSingleTapPauseChanged: (Boolean) -> Unit,
    onEdgeHold2xChanged: (Boolean) -> Unit,
    onDoubleTapChanged: (Boolean) -> Unit,
    onTripleTapChanged: (Boolean) -> Unit,
    onExportFullBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onApplyLiveWallpaper: () -> Unit,
) {
    val themeModes = listOf(
        AppThemeMode.SYSTEM to R.string.theme_system,
        AppThemeMode.LIGHT to R.string.theme_light,
        AppThemeMode.DARK to R.string.theme_dark,
        AppThemeMode.AMOLED to R.string.theme_amoled,
    )
    val colorPalettes = listOf(
        AppColorPalette.CYAN_NIGHT to R.string.palette_cyan_night,
        AppColorPalette.CORAL_PEACH to R.string.palette_coral_peach,
        AppColorPalette.EMERALD_MINT to R.string.palette_emerald_mint,
        AppColorPalette.INDIGO_LAVENDER to R.string.palette_indigo_lavender,
        AppColorPalette.AMBER_SLATE to R.string.palette_amber_slate,
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Spacer(modifier = Modifier.height(6.dp))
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
                    Text(
                        text = stringResource(R.string.settings_appearance_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        themeModes.forEach { (mode, labelRes) ->
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = { onThemeModeSelected(mode) },
                                label = { Text(stringResource(labelRes)) },
                            )
                        }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 2.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_dynamic_colors_title),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                text = stringResource(R.string.settings_dynamic_colors_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = settings.useDynamicColor,
                            onCheckedChange = onUseDynamicColorChanged,
                        )
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 2.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                    )

                    Text(
                        text = stringResource(R.string.settings_palette_title),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    if (settings.useDynamicColor) {
                        Text(
                            text = stringResource(R.string.settings_palette_disabled_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        val manualPaletteEnabled = !settings.useDynamicColor
                        val selectedBorderColor = MaterialTheme.colorScheme.onSecondaryContainer
                        val unselectedBorderColor = MaterialTheme.colorScheme.outlineVariant
                        colorPalettes.forEach { (palette, labelRes) ->
                            val isSelected = settings.colorPalette == palette
                            val preview = previewColorsFor(palette)
                            FilterChip(
                                selected = isSelected,
                                onClick = { onColorPaletteSelected(palette) },
                                enabled = manualPaletteEnabled,
                                label = { Text(stringResource(labelRes)) },
                                leadingIcon = {
                                    val swatchAlpha = if (manualPaletteEnabled) 1f else 0.38f
                                    Canvas(modifier = Modifier.size(14.dp)) {
                                        drawArc(
                                            color = preview.primary.copy(alpha = swatchAlpha),
                                            startAngle = 90f,
                                            sweepAngle = 180f,
                                            useCenter = true,
                                        )
                                        drawArc(
                                            color = preview.secondary.copy(alpha = swatchAlpha),
                                            startAngle = 270f,
                                            sweepAngle = 180f,
                                            useCenter = true,
                                        )
                                        drawCircle(
                                            color = (if (isSelected) selectedBorderColor else unselectedBorderColor)
                                                .copy(alpha = swatchAlpha),
                                            style = Stroke(width = if (isSelected) 1.5.dp.toPx() else 0.75.dp.toPx()),
                                        )
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }

        item {
            RotationTimerCard(
                timerIntervalSeconds = settings.timerIntervalSeconds,
                onTimerIntervalSelected = onTimerIntervalSelected,
            )
        }

        item {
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
                    Text(
                        text = stringResource(R.string.settings_favorite_frequency_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(R.string.settings_favorite_frequency_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        (MIN_FAVORITE_WEIGHT..MAX_FAVORITE_WEIGHT).forEach { weight ->
                            FilterChip(
                                selected = settings.favoriteWeight == weight,
                                onClick = { onFavoriteWeightSelected(weight) },
                                label = { Text(stringResource(R.string.settings_favorite_weight_chip, weight)) },
                            )
                        }
                    }
                }
            }
        }

        item {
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
                    Text(
                        text = stringResource(R.string.settings_video_lockscreen_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(R.string.settings_video_lockscreen_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .selectable(
                                selected = settings.longVideoBehavior == LongVideoBehavior.LET_FINISH,
                                role = Role.RadioButton,
                                onClick = { onLongVideoBehaviorSelected(LongVideoBehavior.LET_FINISH) },
                            )
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                    ) {
                        RadioButton(
                            selected = settings.longVideoBehavior == LongVideoBehavior.LET_FINISH,
                            onClick = null,
                        )
                        Text(
                            text = stringResource(R.string.settings_long_video_finish),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .selectable(
                                selected = settings.longVideoBehavior == LongVideoBehavior.CUT_AT_TIMER,
                                role = Role.RadioButton,
                                onClick = { onLongVideoBehaviorSelected(LongVideoBehavior.CUT_AT_TIMER) },
                            )
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                    ) {
                        RadioButton(
                            selected = settings.longVideoBehavior == LongVideoBehavior.CUT_AT_TIMER,
                            onClick = null,
                        )
                        Text(
                            text = stringResource(R.string.settings_long_video_cut),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 4.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_lockscreen_video_title),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                text = stringResource(R.string.settings_lockscreen_video_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = settings.playVideoOnLockScreen,
                            onCheckedChange = onPlayVideoOnLockScreenChanged,
                        )
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 4.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                    )

                    Text(
                        text = stringResource(R.string.settings_lockscreen_album_title),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = stringResource(R.string.settings_lockscreen_album_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        FilterChip(
                            selected = settings.lockScreenAlbumId == null,
                            onClick = { onLockScreenAlbumSelected(null) },
                            label = { Text(stringResource(R.string.settings_lockscreen_album_same_as_home)) },
                        )
                        albums.forEach { album ->
                            FilterChip(
                                selected = settings.lockScreenAlbumId == album.id,
                                onClick = { onLockScreenAlbumSelected(album.id) },
                                label = {
                                    Text(
                                        stringResource(
                                            R.string.albums_chip_label,
                                            album.name,
                                            album.totalMediaCount,
                                        ),
                                    )
                                },
                            )
                        }
                    }

                    val selectedLockAlbum = albums.find { it.id == settings.lockScreenAlbumId }
                    if (selectedLockAlbum != null && selectedLockAlbum.totalMediaCount == 0) {
                        Text(
                            text = stringResource(R.string.settings_lockscreen_album_empty_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    if (settings.lockScreenAlbumId != null) {
                        val lockScreenRotationModes = listOf(
                            LockScreenRotationMode.ON_LOCK to R.string.settings_lockscreen_rotation_on_lock,
                            LockScreenRotationMode.FOLLOW_TIMER to R.string.settings_lockscreen_rotation_follow_timer,
                            LockScreenRotationMode.FIXED to R.string.settings_lockscreen_rotation_fixed,
                        )
                        Text(
                            text = stringResource(R.string.settings_lockscreen_rotation_title),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            lockScreenRotationModes.forEach { (mode, labelRes) ->
                                FilterChip(
                                    selected = settings.lockScreenRotationMode == mode,
                                    onClick = { onLockScreenRotationModeSelected(mode) },
                                    label = { Text(stringResource(labelRes)) },
                                )
                            }
                        }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 4.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_reshuffle_on_restart_title),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                text = stringResource(R.string.settings_reshuffle_on_restart_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = settings.reshuffleOnServiceRestart,
                            onCheckedChange = onReshuffleOnServiceRestartChanged,
                        )
                    }
                }
            }
        }

        item {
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
                    Text(
                        text = stringResource(R.string.settings_gestures_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_gesture_single_tap_title),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                text = stringResource(R.string.settings_gesture_single_tap_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = settings.singleTapPauseVideoEnabled,
                            onCheckedChange = onSingleTapPauseChanged,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_gesture_edge_hold_title),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                text = stringResource(R.string.settings_gesture_edge_hold_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = settings.edgeHoldSpeed2xEnabled,
                            onCheckedChange = onEdgeHold2xChanged,
                        )
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 2.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.settings_gesture_double_tap),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(
                            checked = settings.doubleTapNextEnabled,
                            onCheckedChange = onDoubleTapChanged,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.settings_gesture_triple_tap),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(
                            checked = settings.tripleTapPreviousEnabled,
                            onCheckedChange = onTripleTapChanged,
                        )
                    }
                }
            }
        }

        item {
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
                    Text(
                        text = stringResource(R.string.settings_backup_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(R.string.settings_backup_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = onExportFullBackup,
                        enabled = !isBackupBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                    ) {
                        Icon(Icons.Default.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.settings_export_all))
                    }
                    FilledTonalButton(
                        onClick = onImportBackup,
                        enabled = !isBackupBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                    ) {
                        Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.settings_import_backup))
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = stringResource(R.string.settings_widgets_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(R.string.settings_widgets_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item {
            FilledTonalButton(
                onClick = onApplyLiveWallpaper,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Icon(Icons.Default.Wallpaper, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.settings_open_wallpaper_picker))
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                HorizontalDivider(
                    modifier = Modifier.padding(bottom = 8.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                )
                Text(
                    text = stringResource(R.string.settings_about_version, BuildConfig.VERSION_NAME),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = stringResource(R.string.settings_about_footer),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun AlbumNameDialog(
    title: String,
    initialName: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var text by remember(initialName) { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(stringResource(R.string.dialog_album_name_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(text) },
                enabled = text.trim().isNotEmpty(),
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

private fun buildBackupFileName(prefix: String): String {
    val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    return "UltimateWallpapers_${prefix}_$stamp.json"
}

private fun sanitizeFilenameSegment(raw: String): String =
    raw.trim()
        .replace(Regex("[^a-zA-Z0-9_-]+"), "_")
        .trim('_')
        .take(32)
        .ifBlank { "album" }

private enum class TimerUnit(
    val labelRes: Int,
    val min: Int,
    val max: Int,
    val defaultValue: Int,
    val shortFormatRes: Int,
) {
    SECONDS(R.string.timer_unit_seconds, 15, 59, 30, R.string.timer_unit_seconds_short),
    MINUTES(R.string.timer_unit_minutes, 1, 59, 5, R.string.timer_unit_minutes_short),
    HOURS(R.string.timer_unit_hours, 1, 24, 1, R.string.timer_unit_hours_short);

    fun toSeconds(value: Int): Int {
        val clamped = value.coerceIn(min, max)
        return when (this) {
            SECONDS -> clamped
            MINUTES -> clamped * 60
            HOURS -> clamped * 3600
        }
    }
}

private fun rotationUnitAndValue(totalSeconds: Int): Pair<TimerUnit, Int> = when {
    totalSeconds < 60 -> TimerUnit.SECONDS to totalSeconds.coerceIn(15, 59)
    totalSeconds >= 3600 && totalSeconds % 3600 == 0 -> TimerUnit.HOURS to (totalSeconds / 3600).coerceIn(1, 24)
    else -> TimerUnit.MINUTES to (totalSeconds / 60).coerceIn(1, 59)
}

@Composable
private fun formatRotationDuration(totalSeconds: Int): String = when {
    totalSeconds < 60 -> stringResource(R.string.timer_unit_seconds_short, totalSeconds)
    totalSeconds % 3600 == 0 -> stringResource(R.string.timer_unit_hours_short, totalSeconds / 3600)
    totalSeconds % 60 == 0 -> stringResource(R.string.timer_unit_minutes_short, totalSeconds / 60)
    totalSeconds < 3600 -> stringResource(
        R.string.timer_duration_min_sec,
        totalSeconds / 60,
        totalSeconds % 60,
    )
    else -> {
        val h = totalSeconds / 3600
        val rem = totalSeconds % 3600
        val m = rem / 60
        val s = rem % 60
        if (s == 0) {
            stringResource(R.string.timer_duration_hour_min, h, m)
        } else {
            stringResource(R.string.timer_duration_hour_min_sec, h, m, s)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RotationTimerCard(
    timerIntervalSeconds: Int,
    onTimerIntervalSelected: (Int) -> Unit,
) {
    var selectedUnit by remember { mutableStateOf(rotationUnitAndValue(timerIntervalSeconds).first) }
    var draftValue by remember { mutableIntStateOf(rotationUnitAndValue(timerIntervalSeconds).second) }
    var isDragging by remember { mutableStateOf(false) }
    var showSavedFeedback by remember { mutableStateOf(false) }
    var savedFeedbackNonce by remember { mutableIntStateOf(0) }

    LaunchedEffect(timerIntervalSeconds) {
        if (!isDragging) {
            val (unit, value) = rotationUnitAndValue(timerIntervalSeconds)
            selectedUnit = unit
            draftValue = value
        }
    }

    LaunchedEffect(savedFeedbackNonce) {
        if (savedFeedbackNonce > 0) {
            showSavedFeedback = true
            delay(1_200L)
            showSavedFeedback = false
        }
    }

    fun commitTimerInterval(seconds: Int) {
        onTimerIntervalSelected(seconds)
        savedFeedbackNonce++
    }

    val pillContainerColor by animateColorAsState(
        targetValue = if (showSavedFeedback) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        label = "rotationTimerPillContainer",
    )
    val pillContentColor by animateColorAsState(
        targetValue = if (showSavedFeedback) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.primary
        },
        label = "rotationTimerPillContent",
    )

    val displayedSeconds = if (isDragging) {
        selectedUnit.toSeconds(draftValue)
    } else {
        timerIntervalSeconds
    }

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.timer_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = pillContainerColor,
                    contentColor = pillContentColor,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        AnimatedVisibility(visible = showSavedFeedback) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = stringResource(R.string.timer_saved_cd),
                                modifier = Modifier.size(14.dp),
                            )
                        }
                        Text(
                            text = formatRotationDuration(displayedSeconds),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
            Text(
                text = stringResource(R.string.timer_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier.fillMaxWidth(),
            ) {
                val units = TimerUnit.entries
                units.forEachIndexed { index, unit ->
                    SegmentedButton(
                        selected = selectedUnit == unit,
                        onClick = {
                            if (selectedUnit != unit) {
                                selectedUnit = unit
                                draftValue = unit.defaultValue
                                isDragging = false
                                commitTimerInterval(unit.toSeconds(unit.defaultValue))
                            }
                        },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = units.size),
                        label = {
                            Text(
                                stringResource(unit.labelRes),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilledTonalIconButton(
                        onClick = {
                            val next = (draftValue - 1).coerceIn(selectedUnit.min, selectedUnit.max)
                            draftValue = next
                            isDragging = false
                            commitTimerInterval(selectedUnit.toSeconds(next))
                        },
                        enabled = draftValue > selectedUnit.min,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Remove,
                            contentDescription = stringResource(R.string.cd_decrease),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Slider(
                        value = draftValue.toFloat(),
                        onValueChange = { raw ->
                            isDragging = true
                            draftValue = raw.roundToInt().coerceIn(selectedUnit.min, selectedUnit.max)
                        },
                        onValueChangeFinished = {
                            isDragging = false
                            commitTimerInterval(selectedUnit.toSeconds(draftValue))
                        },
                        valueRange = selectedUnit.min.toFloat()..selectedUnit.max.toFloat(),
                        steps = (selectedUnit.max - selectedUnit.min - 1).coerceAtLeast(0),
                        modifier = Modifier.weight(1f),
                    )
                    FilledTonalIconButton(
                        onClick = {
                            val next = (draftValue + 1).coerceIn(selectedUnit.min, selectedUnit.max)
                            draftValue = next
                            isDragging = false
                            commitTimerInterval(selectedUnit.toSeconds(next))
                        },
                        enabled = draftValue < selectedUnit.max,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = stringResource(R.string.cd_increase),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 44.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(selectedUnit.shortFormatRes, selectedUnit.min),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = stringResource(selectedUnit.shortFormatRes, selectedUnit.max),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (displayedSeconds < 30) {
                Text(
                    text = stringResource(R.string.timer_battery_warning),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun launchLiveWallpaperPicker(context: Context) {
    val specificIntent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
        putExtra(
            WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
            ComponentName(context, UltimateWallpaperService::class.java),
        )
    }
    runCatching {
        context.startActivity(specificIntent)
    }.onFailure {
        runCatching {
            context.startActivity(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER))
        }
    }
}
