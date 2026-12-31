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
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ultimatewallpapers.R
import io.github.ultimatewallpapers.data.db.AlbumSourceEntity
import io.github.ultimatewallpapers.data.db.AlbumSummary
import io.github.ultimatewallpapers.data.db.MediaItemEntity
import io.github.ultimatewallpapers.data.model.MAX_FAVORITE_WEIGHT
import io.github.ultimatewallpapers.data.model.MIN_FAVORITE_WEIGHT
import io.github.ultimatewallpapers.data.model.MediaType
import io.github.ultimatewallpapers.data.model.SourceType
import io.github.ultimatewallpapers.data.model.resolveFavoriteWeight
import io.github.ultimatewallpapers.ui.framing.FramingEditorTab
import io.github.ultimatewallpapers.ui.framing.LivePeekOverlay
import io.github.ultimatewallpapers.ui.framing.MediaPickerBottomSheet
import io.github.ultimatewallpapers.ui.framing.MediaThumbnailBox
import io.github.ultimatewallpapers.ui.framing.holdToPeekGesture
import io.github.ultimatewallpapers.wallpaper.UltimateWallpaperService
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

private enum class AppScreen {
    HOME,
    CHOOSE_HOME,
    CHOOSE_LOCK,
    EDITOR,
    ALBUMS,
    SETTINGS,
    SETTINGS_VIDEO,
    SETTINGS_GESTURES,
    SETTINGS_APPEARANCE,
    SETTINGS_BACKUP,
    SETTINGS_ADVANCED,
}

@Composable
fun UltimateWallpapersScreen(viewModel: MainViewModel) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    val selectedAlbumId by viewModel.selectedAlbumId.collectAsStateWithLifecycle()
    val sources by viewModel.selectedAlbumSources.collectAsStateWithLifecycle()
    val albumMedia by viewModel.selectedAlbumMedia.collectAsStateWithLifecycle()
    val editorAlbumMedia by viewModel.editorAlbumMedia.collectAsStateWithLifecycle()
    val editorQueue by viewModel.editorQueue.collectAsStateWithLifecycle()
    val editorQueueAnchor by viewModel.editorQueueAnchor.collectAsStateWithLifecycle()
    val editorOnlyUnframed by viewModel.editorOnlyUnframed.collectAsStateWithLifecycle()
    val previousEditedMediaId by viewModel.previousEditedMediaId.collectAsStateWithLifecycle()
    val albumCovers by viewModel.albumCovers.collectAsStateWithLifecycle()
    val homePreview by viewModel.homePreview.collectAsStateWithLifecycle()
    val lockPreview by viewModel.lockPreview.collectAsStateWithLifecycle()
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

    // Names of the screens opened one over the other, the first one being the home of the app
    var screenStack by rememberSaveable { mutableStateOf(listOf(AppScreen.HOME.name)) }
    val screen = AppScreen.valueOf(screenStack.last())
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
        val result = snackbarHostState.showSnackbar(
            message = feedback.message,
            actionLabel = if (feedback.onUndo != null) actionUndoLabel else null,
            duration = if (feedback.onUndo != null) SnackbarDuration.Long else SnackbarDuration.Short,
        )
        if (result == SnackbarResult.ActionPerformed) feedback.onUndo?.invoke()
        if (viewModel.actionFeedback.value?.token == feedback.token) {
            viewModel.dismissActionFeedback()
        }
    }

    fun open(target: AppScreen) {
        if (target != screen) screenStack = screenStack - target.name + target.name
    }

    fun openEditorOnCurrentWallpaper() {
        viewModel.selectCurrentLiveMediaForEditing()
        open(AppScreen.EDITOR)
    }

    fun goBack() {
        if (screen == AppScreen.EDITOR) {
            viewModel.flushDraft()
            viewModel.refreshScreenPreviews()
        }
        if (screenStack.size > 1) screenStack = screenStack.dropLast(1)
    }

    BackHandler(enabled = screenStack.size > 1) { goBack() }

    // When returning to the app from background while already in the editor,
    // automatically refresh to the current live wallpaper if it changed while away.
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestScreen by rememberUpdatedState(screen)
    var liveMediaIdAtPause by remember { mutableStateOf<Long?>(null) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    viewModel.flushDraft()
                    liveMediaIdAtPause = viewModel.runtimeStatus.value.currentMediaId
                }

                Lifecycle.Event.ON_RESUME -> {
                    val liveNow = viewModel.runtimeStatus.value.currentMediaId
                    if (latestScreen == AppScreen.EDITOR && liveNow != null && liveNow != liveMediaIdAtPause) {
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
                    viewModel.refreshScreenPreviews()
                }

                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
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

    val latestTarget by rememberUpdatedState(
        if (screen == AppScreen.CHOOSE_LOCK) WallpaperTarget.LOCK else WallpaperTarget.HOME,
    )
    val wallpaperFolderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        viewModel.usePhotosOn(latestTarget, folder = uri, files = emptyList())
    }

    val wallpaperFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        viewModel.usePhotosOn(latestTarget, folder = null, files = uris)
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
    val lockScreenAlbum = albums.find { it.id == settings.lockScreenAlbumId }
    val editorAlbumName = albums.find { it.id == editingMedia?.albumId }?.name
        ?: stringResource(R.string.album_default_label)

    /** A lock screen that follows the home screen shares its photo. */
    fun customizeWallpaperOf(target: WallpaperTarget) {
        val ownLockPreview = lockPreview?.takeIf { target == WallpaperTarget.LOCK }
        if (ownLockPreview != null) {
            viewModel.selectMediaForEditing(ownLockPreview.media)
            open(AppScreen.EDITOR)
        } else {
            openEditorOnCurrentWallpaper()
        }
    }

    fun openQueue() {
        viewModel.refreshQueueSnapshot()
        showQueueSheet = true
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(innerPadding),
            ) {
                if (isSyncing || isBackupBusy) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                when (screen) {
                    AppScreen.HOME -> HomeScreen(
                        homeAlbum = albums.firstOrNull { it.isActive },
                        lockAlbum = lockScreenAlbum,
                        homePreview = homePreview,
                        lockPreview = lockPreview,
                        settings = settings,
                        status = runtimeStatus,
                        onOpenSettings = { open(AppScreen.SETTINGS) },
                        onCustomize = { customizeWallpaperOf(it) },
                        onChange = { target ->
                            open(if (target == WallpaperTarget.LOCK) AppScreen.CHOOSE_LOCK else AppScreen.CHOOSE_HOME)
                        },
                        onApplyLiveWallpaper = { launchLiveWallpaperPicker(context) },
                        onPrevious = { viewModel.skipPrevious() },
                        onNext = { viewModel.skipNext() },
                        onTogglePause = { viewModel.toggleTimerPaused() },
                        onOpenQueue = { openQueue() },
                    )

                    AppScreen.CHOOSE_HOME, AppScreen.CHOOSE_LOCK -> {
                        val target = latestTarget
                        val ownLockPreview = lockPreview?.takeIf { target == WallpaperTarget.LOCK }
                        key(target) {
                            WallpaperChoiceScreen(
                                target = target,
                                albums = albums,
                                albumCovers = albumCovers,
                                preview = ownLockPreview ?: homePreview,
                                settings = settings,
                                isServiceRunning = runtimeStatus.isServiceRunning,
                                isBusy = isSyncing || isBackupBusy,
                                onBack = { goBack() },
                                onFrame = { customizeWallpaperOf(target) },
                                onFollowHomeChanged = { viewModel.setLockScreenFollowsHome(it) },
                                onPickFolder = {
                                    runCatching { wallpaperFolderPicker.launch(null) }
                                        .onFailure {
                                            viewModel.reportProblem(
                                                resources.getString(R.string.error_folder_picker_unavailable),
                                            )
                                        }
                                },
                                onPickFiles = {
                                    runCatching { wallpaperFilePicker.launch(SUPPORTED_PICKER_MIMES) }
                                        .onFailure {
                                            viewModel.reportProblem(
                                                resources.getString(R.string.error_file_picker_unavailable),
                                            )
                                        }
                                },
                                onUseAlbum = { viewModel.useAlbumOn(target, it) },
                                onCreateAlbum = { showCreateAlbumDialog = true },
                                onRotationEnabledChanged = { viewModel.setRotationEnabled(it) },
                                onIntervalSelected = { viewModel.setTimerIntervalSeconds(it) },
                                onLockRotationModeSelected = { viewModel.setLockScreenRotationMode(it) },
                                onApplyLiveWallpaper = { launchLiveWallpaperPicker(context) },
                            )
                        }
                    }

                    AppScreen.EDITOR -> FramingEditorTab(
                        albumName = editorAlbumName,
                        albumMedia = editorAlbumMedia,
                        queue = editorQueue,
                        queueAnchor = editorQueueAnchor,
                        editingMedia = editingMedia,
                        previousMediaId = previousEditedMediaId,
                        liveMediaId = runtimeStatus.currentMediaId,
                        draftConfig = draftVisualConfig,
                        isSaving = hasUnsavedDraftChanges,
                        onlyUnframed = editorOnlyUnframed,
                        undoCount = undoCount,
                        redoCount = redoCount,
                        settings = settings,
                        onBack = { goBack() },
                        onGoToNeighbor = { viewModel.goToNeighborMedia(it) },
                        onOnlyUnframedChanged = { viewModel.setEditorOnlyUnframed(it) },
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
                        onResetAll = { viewModel.resetWholeDraft() },
                        onCopySettingsFrom = { viewModel.copySettingsFrom(it) },
                        onCopySettingsTo = { viewModel.copySettingsTo(it) },
                        onTransitionModeSelected = { viewModel.setTransitionMode(it) },
                        onTransitionDurationChanged = { viewModel.setTransitionDurationMs(it) },
                        onStartFromThisWallpaper = { viewModel.startFromEditingMediaNow() },
                        onResetMediaOverride = { viewModel.resetCurrentMediaOverride() },
                        onApplyToAlbum = { clearOverrides ->
                            viewModel.applyDraftToSelectedAlbum(clearOverrides)
                        },
                        onSaveGlobalDefault = { viewModel.saveDraftAsGlobalDefault() },
                        onToggleFavorite = { viewModel.toggleMediaFavorite(it) },
                    )

                    AppScreen.ALBUMS -> {
                        ScreenHeader(stringResource(R.string.albums_section_title), onBack = { goBack() })
                        AlbumsTab(
                            albums = albums,
                            selectedAlbum = selectedAlbum,
                            lockScreenAlbumId = settings.lockScreenAlbumId,
                            defaultFavoriteWeight = settings.favoriteWeight,
                            sources = sources,
                            persistedReadUris = persistedReadUris,
                            pendingOverridesCount = pendingOverridesCount,
                            albumMedia = albumMedia,
                            isSyncing = isSyncing || isBackupBusy,
                            lastSyncSummary = lastSyncSummary,
                            onApplyLiveWallpaper = { launchLiveWallpaperPicker(context) },
                            onSelectAlbum = { viewModel.selectAlbum(it) },
                            onActivateAlbum = { viewModel.activateAlbum(it) },
                            onLockScreenAlbumSelected = { viewModel.setLockScreenAlbumId(it) },
                            onFavoriteWeightSelected = { albumId, weight -> viewModel.setFavoriteWeight(albumId, weight) },
                            onOpenCreateAlbum = { showCreateAlbumDialog = true },
                            onOpenRenameAlbum = { showRenameAlbumDialog = true },
                            onOpenDeleteAlbum = { showDeleteAlbumDialog = true },
                            onExportSelectedAlbum = {
                                val albumName = selectedAlbum?.name ?: "album"
                                val filename = buildBackupFileName("album_${sanitizeFilenameSegment(albumName)}")
                                runCatching { exportAlbumPicker.launch(filename) }
                                    .onFailure {
                                        viewModel.reportSyncNote(resources.getString(R.string.error_save_picker_unavailable))
                                    }
                            },
                            onAddFolder = {
                                runCatching { folderPicker.launch(null) }
                                    .onFailure {
                                        viewModel.reportSyncNote(resources.getString(R.string.error_folder_picker_unavailable))
                                    }
                            },
                            onAddFiles = {
                                runCatching { filePicker.launch(SUPPORTED_PICKER_MIMES) }
                                    .onFailure {
                                        viewModel.reportSyncNote(resources.getString(R.string.error_file_picker_unavailable))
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
                                                resources.getString(R.string.error_folder_picker_unavailable),
                                            )
                                        }
                                } else {
                                    runCatching { reauthFilePicker.launch(SUPPORTED_PICKER_MIMES) }
                                        .onFailure {
                                            reauthorizingSource = null
                                            viewModel.reportSyncNote(
                                                resources.getString(R.string.error_file_picker_unavailable),
                                            )
                                        }
                                }
                            },
                            onRemoveSource = { viewModel.removeSource(it) },
                            onBrowseFolder = { folder -> browsingFolderSource = folder },
                            onOpenMediaToCustomize = { media ->
                                viewModel.selectMediaForEditing(media)
                                open(AppScreen.EDITOR)
                            },
                            onPeekFileStart = { media -> albumTabPeekMedia = media },
                            onPeekFileEnd = { albumTabPeekMedia = null },
                        )
                    }

                    AppScreen.SETTINGS -> SettingsHome(
                        onBack = { goBack() },
                        onOpenAlbums = { open(AppScreen.ALBUMS) },
                        onOpenPage = { page ->
                            open(
                                when (page) {
                                    SettingsPage.VIDEO -> AppScreen.SETTINGS_VIDEO
                                    SettingsPage.GESTURES -> AppScreen.SETTINGS_GESTURES
                                    SettingsPage.APPEARANCE -> AppScreen.SETTINGS_APPEARANCE
                                    SettingsPage.BACKUP -> AppScreen.SETTINGS_BACKUP
                                    SettingsPage.ADVANCED -> AppScreen.SETTINGS_ADVANCED
                                },
                            )
                        },
                    )

                    AppScreen.SETTINGS_VIDEO,
                    AppScreen.SETTINGS_GESTURES,
                    AppScreen.SETTINGS_APPEARANCE,
                    AppScreen.SETTINGS_BACKUP,
                    AppScreen.SETTINGS_ADVANCED,
                    -> SettingsPageScreen(
                        page = when (screen) {
                            AppScreen.SETTINGS_VIDEO -> SettingsPage.VIDEO
                            AppScreen.SETTINGS_GESTURES -> SettingsPage.GESTURES
                            AppScreen.SETTINGS_APPEARANCE -> SettingsPage.APPEARANCE
                            AppScreen.SETTINGS_BACKUP -> SettingsPage.BACKUP
                            else -> SettingsPage.ADVANCED
                        },
                        settings = settings,
                        isBackupBusy = isBackupBusy,
                        onBack = { goBack() },
                        onThemeModeSelected = { viewModel.setThemeMode(it) },
                        onUseDynamicColorChanged = { viewModel.setUseDynamicColor(it) },
                        onColorPaletteSelected = { viewModel.setColorPalette(it) },
                        onLongVideoBehaviorSelected = { viewModel.setLongVideoBehavior(it) },
                        onPlayVideoOnLockScreenChanged = { viewModel.setPlayVideoOnLockScreen(it) },
                        onReshuffleOnServiceRestartChanged = { viewModel.setReshuffleOnServiceRestart(it) },
                        onTransitionModeSelected = { viewModel.setTransitionMode(it) },
                        onTransitionDurationChanged = { viewModel.setTransitionDurationMs(it) },
                        onSingleTapPauseChanged = { viewModel.setSingleTapPauseVideo(it) },
                        onEdgeHold2xChanged = { viewModel.setEdgeHoldSpeed2x(it) },
                        onDoubleTapChanged = { viewModel.setDoubleTapNext(it) },
                        onTripleTapChanged = { viewModel.setTripleTapPrevious(it) },
                        onOpenQueue = { openQueue() },
                        onExportFullBackup = {
                            runCatching { exportFullPicker.launch(buildBackupFileName("backup")) }
                                .onFailure {
                                    viewModel.reportProblem(resources.getString(R.string.error_save_picker_unavailable))
                                }
                        },
                        onImportBackup = {
                            runCatching { importBackupPicker.launch(BACKUP_OPEN_MIMES) }
                                .onFailure {
                                    viewModel.reportProblem(resources.getString(R.string.error_file_picker_unavailable))
                                }
                        },
                        onApplyLiveWallpaper = { launchLiveWallpaperPicker(context) },
                    )
                }
            }
        }

        // In the editor, messages must not cover the buttons at the bottom
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = if (screen == AppScreen.EDITOR) {
                Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(top = 60.dp)
            } else {
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
            },
        )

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
                open(AppScreen.EDITOR)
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
                if (screen == AppScreen.CHOOSE_HOME || screen == AppScreen.CHOOSE_LOCK) {
                    viewModel.createAlbum(name, latestTarget)
                    // The new album is empty: go where photos are added to it
                    open(AppScreen.ALBUMS)
                } else {
                    viewModel.createAlbum(name, WallpaperTarget.HOME)
                }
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
            onGoToAlbums = { open(AppScreen.ALBUMS) },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AlbumsTab(
    albums: List<AlbumSummary>,
    selectedAlbum: AlbumSummary?,
    lockScreenAlbumId: Long?,
    defaultFavoriteWeight: Int,
    sources: List<AlbumSourceEntity>,
    persistedReadUris: Set<String>,
    pendingOverridesCount: Int,
    albumMedia: List<MediaItemEntity>,
    isSyncing: Boolean,
    lastSyncSummary: String?,
    onApplyLiveWallpaper: () -> Unit,
    onSelectAlbum: (Long) -> Unit,
    onActivateAlbum: (Long) -> Unit,
    onLockScreenAlbumSelected: (Long?) -> Unit,
    onFavoriteWeightSelected: (Long, Int) -> Unit,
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
            .navigationBarsPadding()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
            ) {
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
                                    Icons.Default.Home,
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

                        AlbumDestinations(
                            album = selectedAlbum,
                            homeAlbumName = albums.firstOrNull { it.isActive }?.name,
                            lockScreenAlbum = albums.firstOrNull { it.id == lockScreenAlbumId },
                            onUseOnHome = { onActivateAlbum(selectedAlbum.id) },
                            onLockScreenAlbumSelected = onLockScreenAlbumSelected,
                            onApplyLiveWallpaper = onApplyLiveWallpaper,
                        )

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
                FavoriteFrequencyCard(
                    weight = resolveFavoriteWeight(selectedAlbum.favoriteWeight, defaultFavoriteWeight),
                    onWeightSelected = { onFavoriteWeightSelected(selectedAlbum.id, it) },
                )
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

/** Lets the user assign [album] to the home screen and to the lock screen, side by side. */
@Composable
private fun AlbumDestinations(
    album: AlbumSummary,
    homeAlbumName: String?,
    lockScreenAlbum: AlbumSummary?,
    onUseOnHome: () -> Unit,
    onLockScreenAlbumSelected: (Long?) -> Unit,
    onApplyLiveWallpaper: () -> Unit,
) {
    val context = LocalContext.current
    var isOnlyPartlyApplied by remember { mutableStateOf(false) }
    // Refreshed on resume, i.e. also when coming back from the Android wallpaper picker
    LifecycleResumeEffect(context) {
        isOnlyPartlyApplied = isLiveWallpaperOnOneScreenOnly(context)
        onPauseOrDispose {}
    }

    val isLockAlbum = lockScreenAlbum?.id == album.id
    val lockFollowsHome = lockScreenAlbum == null

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.album_use_on_title),
            style = MaterialTheme.typography.titleSmall,
        )
        AlbumDestinationRow(
            icon = Icons.Default.Home,
            title = stringResource(R.string.album_use_on_home),
            subtitle = if (album.isActive) {
                stringResource(R.string.album_use_on_this_album)
            } else {
                stringResource(R.string.album_use_on_currently, homeAlbumName.orEmpty())
            },
            isUsed = album.isActive,
            actionLabel = if (album.isActive) null else stringResource(R.string.album_use_on_apply),
            onAction = onUseOnHome,
        )
        AlbumDestinationRow(
            icon = Icons.Default.Lock,
            title = stringResource(R.string.album_use_on_lock),
            subtitle = when {
                isLockAlbum -> stringResource(R.string.album_use_on_this_album)
                lockScreenAlbum != null -> stringResource(R.string.album_use_on_currently, lockScreenAlbum.name)
                else -> stringResource(R.string.album_use_on_same_as_home)
            },
            isUsed = isLockAlbum || (lockFollowsHome && album.isActive),
            actionLabel = when {
                isLockAlbum -> stringResource(R.string.album_use_on_follow_home)
                lockFollowsHome && album.isActive -> null
                else -> stringResource(R.string.album_use_on_apply)
            },
            onAction = { onLockScreenAlbumSelected(if (isLockAlbum) null else album.id) },
        )
        if (isOnlyPartlyApplied) {
            Text(
                text = stringResource(R.string.wallpaper_partly_applied),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
            FilledTonalButton(onClick = onApplyLiveWallpaper, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.settings_open_wallpaper_picker))
            }
        }
    }
}

@Composable
private fun AlbumDestinationRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    isUsed: Boolean,
    actionLabel: String?,
    onAction: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = if (isUsed) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 60.dp)
                .padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Text(text = subtitle, style = MaterialTheme.typography.bodySmall)
            }
            when {
                actionLabel == null -> Icon(
                    Icons.Default.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .size(20.dp),
                )
                isUsed -> TextButton(onClick = onAction) { Text(actionLabel) }
                else -> Button(onClick = onAction) { Text(actionLabel) }
            }
        }
    }
}

/** True when Android uses this live wallpaper for the home screen or the lock screen, but not both. */
internal fun isLiveWallpaperOnOneScreenOnly(context: Context): Boolean = runCatching {
    val manager = WallpaperManager.getInstance(context)
    // A negative lock id means the lock screen shares the home wallpaper
    if (manager.getWallpaperId(WallpaperManager.FLAG_LOCK) < 0) return@runCatching false
    val onHome = manager.getWallpaperInfo(WallpaperManager.FLAG_SYSTEM)?.packageName == context.packageName
    val onLock = manager.getWallpaperInfo(WallpaperManager.FLAG_LOCK)?.packageName == context.packageName
    onHome != onLock
}.getOrDefault(false)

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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FavoriteFrequencyCard(weight: Int, onWeightSelected: (Int) -> Unit) {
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
                text = stringResource(R.string.albums_favorite_frequency_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = stringResource(R.string.albums_favorite_frequency_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                (MIN_FAVORITE_WEIGHT..MAX_FAVORITE_WEIGHT).forEach { option ->
                    FilterChip(
                        selected = option == weight,
                        onClick = { onWeightSelected(option) },
                        label = { Text(stringResource(R.string.albums_favorite_weight_chip, option)) },
                    )
                }
            }
        }
    }
}
