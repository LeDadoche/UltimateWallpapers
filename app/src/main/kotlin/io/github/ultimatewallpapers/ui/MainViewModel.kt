// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers.ui

import android.app.Application
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.ultimatewallpapers.R
import io.github.ultimatewallpapers.UltimateWallpapersApp
import io.github.ultimatewallpapers.data.backup.BackupDocument
import io.github.ultimatewallpapers.data.backup.BackupImportMode
import io.github.ultimatewallpapers.data.backup.BackupImportResult
import io.github.ultimatewallpapers.data.db.AlbumSourceEntity
import io.github.ultimatewallpapers.data.db.AlbumSummary
import io.github.ultimatewallpapers.data.db.MediaItemEntity
import io.github.ultimatewallpapers.data.model.AppColorPalette
import io.github.ultimatewallpapers.data.model.AppSettings
import io.github.ultimatewallpapers.data.model.AppThemeMode
import io.github.ultimatewallpapers.data.model.EffectiveVisualConfig
import io.github.ultimatewallpapers.data.model.FilterConfig
import io.github.ultimatewallpapers.data.model.FramingConfig
import io.github.ultimatewallpapers.data.model.LockScreenRotationMode
import io.github.ultimatewallpapers.data.model.LongVideoBehavior
import io.github.ultimatewallpapers.data.model.SourceType
import io.github.ultimatewallpapers.data.model.SyncResult
import io.github.ultimatewallpapers.data.model.TransitionMode
import io.github.ultimatewallpapers.data.prefs.LastPlace
import io.github.ultimatewallpapers.data.repository.DeletedBackup
import io.github.ultimatewallpapers.data.repository.QueueSnapshot
import io.github.ultimatewallpapers.wallpaper.WallpaperCommand
import io.github.ultimatewallpapers.wallpaper.WallpaperRuntimeStatus
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class UndoDeletePrompt(
    val token: Long,
    val message: String,
    val backup: DeletedBackup,
)

data class BackupFeedbackDialogState(
    val title: String,
    val message: String,
    val showGoToAlbumsAction: Boolean = false,
)

data class ActionFeedback(
    val token: Long,
    val message: String,
    val onUndo: (() -> Unit)? = null,
)

/** Which of the two Android screens a choice of photos is meant for. */
enum class WallpaperTarget { HOME, LOCK }

/** What a screen of the phone currently shows. */
data class ScreenPreview(
    val media: MediaItemEntity,
    val config: EffectiveVisualConfig,
)

/** Stored state of a media when it was opened in the editor, so undoing everything restores exactly that. */
private data class OpenedState(
    val config: Pair<FramingConfig, FilterConfig>,
    val framingJson: String?,
    val filterJson: String?,
)

/** Everything needed to open a photo again exactly as it was left, with its undo history. */
private data class ReturnPoint(
    val mediaId: Long,
    val queueAnchor: Int,
    val onlyUnframed: Boolean,
    val config: Pair<FramingConfig, FilterConfig>,
    val opened: OpenedState?,
    val undo: List<Pair<FramingConfig, FilterConfig>>,
    val redo: List<Pair<FramingConfig, FilterConfig>>,
)

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as UltimateWallpapersApp
    private val repository = app.repository
    private val settingsRepository = app.settingsRepository
    private val commandBus = app.commandBus

    val albums: StateFlow<List<AlbumSummary>> = repository.albumSummariesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _selectedAlbumId = MutableStateFlow<Long?>(null)
    val selectedAlbumId: StateFlow<Long?> = _selectedAlbumId.asStateFlow()

    val selectedAlbumSources: StateFlow<List<AlbumSourceEntity>> = _selectedAlbumId
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else repository.observeSources(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val selectedAlbumMedia: StateFlow<List<MediaItemEntity>> = _selectedAlbumId
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else repository.observeMediaForAlbum(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val selectedAlbumPendingOverridesCount: StateFlow<Int> = _selectedAlbumId
        .flatMapLatest { id ->
            if (id == null) flowOf(0) else repository.observePendingOverrideCount(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    private val _persistedReadUris = MutableStateFlow<Set<String>>(emptySet())
    val persistedReadUris: StateFlow<Set<String>> = _persistedReadUris.asStateFlow()

    private val _pendingImportDocument = MutableStateFlow<BackupDocument?>(null)
    val pendingImportDocument: StateFlow<BackupDocument?> = _pendingImportDocument.asStateFlow()

    private val _backupFeedback = MutableStateFlow<BackupFeedbackDialogState?>(null)
    val backupFeedback: StateFlow<BackupFeedbackDialogState?> = _backupFeedback.asStateFlow()

    private val _isBackupBusy = MutableStateFlow(false)
    val isBackupBusy: StateFlow<Boolean> = _isBackupBusy.asStateFlow()

    val settings: StateFlow<AppSettings> = repository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    val runtimeStatus: StateFlow<WallpaperRuntimeStatus> = commandBus.status

    private val _editingMedia = MutableStateFlow<MediaItemEntity?>(null)
    val editingMedia: StateFlow<MediaItemEntity?> = _editingMedia.asStateFlow()

    private val _draftVisualConfig = MutableStateFlow(
        EffectiveVisualConfig(FramingConfig(), FilterConfig())
    )
    val draftVisualConfig: StateFlow<EffectiveVisualConfig> = _draftVisualConfig.asStateFlow()

    // Multi-step Undo/Redo stack & unsaved-edit tracking for Personnalisation
    private val draftUndoStack = ArrayDeque<Pair<FramingConfig, FilterConfig>>()
    private val draftRedoStack = ArrayDeque<Pair<FramingConfig, FilterConfig>>()
    private var lastContinuousUndoStampMs = 0L
    private var savedDraftBaseline: Pair<FramingConfig, FilterConfig> = FramingConfig() to FilterConfig()
    private val _undoCount = MutableStateFlow(0)
    val undoCount: StateFlow<Int> = _undoCount.asStateFlow()
    private val _redoCount = MutableStateFlow(0)
    val redoCount: StateFlow<Int> = _redoCount.asStateFlow()

    private var openedState: OpenedState? = null
    private var autoSaveJob: Job? = null
    private var lastSaveJob: Job? = null
    private var selectionJob: Job? = null
    private var pendingSelectionId: Long? = null
    private val saveMutex = Mutex()

    /** Album of the edited media, which may differ from the one opened in "My albums". */
    val editorAlbumMedia: StateFlow<List<MediaItemEntity>> = _editingMedia
        .map { it?.albumId }
        .distinctUntilChanged()
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repository.observeMediaForAlbum(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** The same media in the order in which the wallpaper shows them, followed by the arrows of the editor. */
    val editorQueue: StateFlow<List<MediaItemEntity>> = _editingMedia
        .map { it?.albumId }
        .distinctUntilChanged()
        .flatMapLatest { id ->
            if (id == null) {
                flowOf(emptyList())
            } else {
                combine(repository.observeMediaForAlbum(id), repository.observeQueueOrder(id)) { media, order ->
                    val byId = media.associateBy { it.id }
                    order.mapNotNull { byId[it] }.ifEmpty { media }
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Tells apart the several places of a favorite in [editorQueue]. */
    private val _editorQueueAnchor = MutableStateFlow(0)
    val editorQueueAnchor: StateFlow<Int> = _editorQueueAnchor.asStateFlow()

    private val _editorOnlyUnframed = MutableStateFlow(false)
    val editorOnlyUnframed: StateFlow<Boolean> = _editorOnlyUnframed.asStateFlow()

    /** The media edited just before the current one, whose effects are the most likely to be reused. */
    private val _previousEditedMediaId = MutableStateFlow<Long?>(null)
    val previousEditedMediaId: StateFlow<Long?> = _previousEditedMediaId.asStateFlow()

    val albumCovers: StateFlow<Map<Long, MediaItemEntity>> = repository.albumCoversFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private val _homePreview = MutableStateFlow<ScreenPreview?>(null)
    val homePreview: StateFlow<ScreenPreview?> = _homePreview.asStateFlow()

    /** Null when the lock screen simply follows the home screen. */
    private val _lockPreview = MutableStateFlow<ScreenPreview?>(null)
    val lockPreview: StateFlow<ScreenPreview?> = _lockPreview.asStateFlow()
    private var previewJob: Job? = null

    private val _hasUnsavedDraftChanges = MutableStateFlow(false)
    val hasUnsavedDraftChanges: StateFlow<Boolean> = _hasUnsavedDraftChanges.asStateFlow()

    /** Whether the media was edited since it was opened, saved or not. */
    private val isMediaEdited = MutableStateFlow(false)
    private var lastEditAtMs = 0L

    /** Photo that the editor left otherwise than through the arrows or the grid. */
    private val _returnPoint = MutableStateFlow<ReturnPoint?>(null)
    val canReturnToLeftMedia: StateFlow<Boolean> = _returnPoint
        .map { it != null }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** Photo that was open when "Not set yet" was turned on. */
    private var filterOrigin: ReturnPoint? = null
    private var lastSeenWallpaperId: Long? = null

    /** Screens to show when the app starts, null until they are known. */
    private val _startScreens = MutableStateFlow<List<AppScreen>?>(null)
    internal val startScreens: StateFlow<List<AppScreen>?> = _startScreens.asStateFlow()
    private val openScreens = MutableStateFlow<List<String>>(emptyList())

    private val _queueSnapshot = MutableStateFlow<QueueSnapshot?>(null)
    val queueSnapshot: StateFlow<QueueSnapshot?> = _queueSnapshot.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    // Quiet inline sync status displayed discreetly inside the Album card (no persistent banners)
    private val _lastSyncSummary = MutableStateFlow<String?>(null)
    val lastSyncSummary: StateFlow<String?> = _lastSyncSummary.asStateFlow()

    // Floating ~5s notification ONLY for deletions (with working Undo button)
    private val _undoDeletePrompt = MutableStateFlow<UndoDeletePrompt?>(null)
    val undoDeletePrompt: StateFlow<UndoDeletePrompt?> = _undoDeletePrompt.asStateFlow()
    private var undoDeleteTimeoutJob: Job? = null

    // Lightweight ~2.2s confirmation feedback for save/apply/reset actions
    private val _actionFeedback = MutableStateFlow<ActionFeedback?>(null)
    val actionFeedback: StateFlow<ActionFeedback?> = _actionFeedback.asStateFlow()
    private var actionFeedbackTimeoutJob: Job? = null
    private var actionFeedbackSeq = 0L

    private var pausePersistJob: Job? = null
    private var lastPauseToggleUptimeMs = 0L
    private var hasLocalPauseOverride = false

    init {
        viewModelScope.launch {
            refreshPersistedReadUris()
            val active = repository.ensureDefaultAlbum()
            val lastPlace = settingsRepository.getLastPlace()
            val screens = AppScreen.toReopen(lastPlace.screens)
            _selectedAlbumId.value = lastPlace.albumId
                ?.takeIf { id -> screens.last() == AppScreen.ALBUMS && repository.albumSummariesFlow.first().any { it.id == id } }
                ?: active.id
            // The editor waits for its photo below, so as not to open empty
            if (screens.last() != AppScreen.EDITOR) _startScreens.value = screens
            val mergedCount = repository.unifyCustomizationsOnce()
            if (mergedCount > 0) {
                _backupFeedback.value = BackupFeedbackDialogState(
                    title = app.getString(R.string.customizations_unified_title),
                    message = app.getString(R.string.customizations_unified_message, mergedCount),
                )
            }
            val blurredCount = repository.blurBlackBackdropsOnce()
            if (blurredCount > 0) {
                val message = app.getString(R.string.black_backdrops_blurred_message, blurredCount)
                val pending = _backupFeedback.value
                _backupFeedback.value = pending?.copy(message = pending.message + "\n\n" + message)
                    ?: BackupFeedbackDialogState(
                        title = app.getString(R.string.black_backdrops_blurred_title),
                        message = message,
                    )
            }
            openLastPlaceInEditor(lastPlace.editedMediaId.takeIf { screens.last() == AppScreen.EDITOR })
            _startScreens.value = screens
            // Sync folders on app open; the queue order only changes if the user opted in
            runSync(active.id, showWhenZero = false, isAutomatic = true)
            if (repository.settingsFlow.first().reshuffleOnServiceRestart) {
                repository.reshuffleUpcomingActiveAlbum(forceFullCycle = false)
            }
            // Leaves alone the photo that may have been opened during the sync
            selectionJob?.join()
            if (_editingMedia.value == null) selectCurrentLiveMediaForEditing() else reconcileEditingMediaIfDeleted()
            refreshQueueSnapshot()
        }

        viewModelScope.launch {
            combine(openScreens, _editingMedia, isMediaEdited, _selectedAlbumId) { screens, media, isEdited, albumId ->
                val isKept = media != null && (isEdited || media.albumId != repository.getActiveAlbumId())
                LastPlace(screens = screens, editedMediaId = media?.id?.takeIf { isKept }, albumId = albumId)
            }
                .filter { it.screens.isNotEmpty() }
                .distinctUntilChanged()
                .collect { settingsRepository.saveLastPlace(it) }
        }

        viewModelScope.launch {
            _selectedAlbumId.collect { app.albumAutoSync.openedAlbumId.value = it }
        }

        viewModelScope.launch {
            app.albumAutoSync.changes.collect { result ->
                if (result.albumId == _selectedAlbumId.value) {
                    _lastSyncSummary.value = formatSyncMessage(result, showWhenZero = false)
                }
                reconcileEditingMediaIfDeleted()
                refreshQueueSnapshot()
                refreshScreenPreviews()
            }
        }

        // Keep queue snapshot updated live whenever the displayed wallpaper changes
        viewModelScope.launch {
            runtimeStatus
                .map { it.currentMediaId to it.cyclePlayedCount }
                .distinctUntilChanged()
                .collect {
                    refreshQueueSnapshot()
                }
        }

        viewModelScope.launch {
            combine(
                runtimeStatus.map { it.currentMediaId },
                repository.settingsFlow.map { it.lockScreenAlbumId },
                repository.albumSummariesFlow.map { list -> list.map { Triple(it.id, it.isActive, it.totalMediaCount) } },
            ) { mediaId, lockAlbumId, albums -> Triple(mediaId, lockAlbumId, albums) }
                .distinctUntilChanged()
                .collect { refreshScreenPreviews() }
        }
    }

    /** Remembers the screens opened one over the other, for the next time the app starts. */
    fun onScreensChanged(names: List<String>) {
        openScreens.value = names
    }

    fun refreshScreenPreviews() {
        previewJob?.cancel()
        previewJob = viewModelScope.launch {
            lastSaveJob?.join()
            val currentSettings = repository.settingsFlow.first()
            val activeId = repository.getActiveAlbumId()
            val home = runtimeStatus.value.currentMediaId
                ?.let { repository.getMediaById(it) }
                ?.takeIf { it.albumId == activeId }
                ?: repository.getCurrentOrStartActiveMedia()
            val lock = currentSettings.lockScreenAlbumId?.let { repository.getCurrentLockScreenMedia(it) }
            _homePreview.value = home?.let { ScreenPreview(it, repository.resolveVisualConfig(it, currentSettings)) }
            _lockPreview.value = lock?.let { ScreenPreview(it, repository.resolveVisualConfig(it, currentSettings)) }
        }
    }

    fun useAlbumOn(target: WallpaperTarget, albumId: Long) {
        when (target) {
            WallpaperTarget.HOME -> activateAlbum(albumId)
            WallpaperTarget.LOCK -> setLockScreenAlbumId(albumId)
        }
    }

    fun setLockScreenFollowsHome(follows: Boolean) {
        viewModelScope.launch {
            setLockScreenAlbumId(if (follows) null else repository.getActiveAlbumId())
        }
    }

    /** Puts a folder, or hand-picked files, in an album of their own and shows it on [target]. */
    fun usePhotosOn(target: WallpaperTarget, folder: Uri?, files: List<Uri>) {
        if (folder == null && files.isEmpty()) return
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                val name = app.getString(
                    R.string.album_name_from_photos,
                    DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date()),
                )
                // The empty album of a fresh install is filled rather than left behind
                val emptyAlbum = albums.value.firstOrNull { it.sourceCount == 0 && it.isActive }
                    ?.takeIf { target == WallpaperTarget.HOME }
                val albumId = emptyAlbum?.id ?: repository.createAlbum(name = name, activate = false)
                val result = if (folder != null) {
                    repository.addFolderSource(albumId, folder, includeSubfolders = true)
                } else {
                    repository.addFileSources(albumId, files)
                }
                val folderName = if (folder != null) {
                    repository.observeSources(albumId).first().firstOrNull()?.displayName
                } else {
                    null
                }
                // Never replaces a name typed by the user
                if (emptyAlbum == null || emptyAlbum.name in LEGACY_DEFAULT_ALBUM_NAMES ||
                    emptyAlbum.name == app.getString(R.string.album_default_name)
                ) {
                    repository.renameAlbum(albumId, folderName?.takeIf { it.isNotBlank() } ?: name)
                }
                if (result.totalCount == 0 && emptyAlbum == null) {
                    // Nothing to show: do not leave the album just created behind
                    repository.deleteAlbumWithBackup(albumId).second?.let { repository.commitDeletionCleanup(it) }
                } else {
                    _selectedAlbumId.value = albumId
                }
                refreshPersistedReadUris()
                _lastSyncSummary.value = formatSyncMessage(result, showWhenZero = true)
                when {
                    result.totalCount == 0 -> emitActionFeedback(app.getString(R.string.feedback_no_photos_found))
                    emptyAlbum != null -> commandBus.send(WallpaperCommand.ReloadActiveAlbum)
                    else -> useAlbumOn(target, albumId)
                }
                refreshQueueSnapshot()
                refreshScreenPreviews()
            } finally {
                _isSyncing.value = false
            }
        }
    }

    /** Stops or resumes the automatic changes of the home screen; videos keep playing. */
    fun setRotationEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setTimerPaused(!enabled)
            if (enabled) commandBus.send(WallpaperCommand.SetTimerPaused(false))
        }
    }

    fun selectAlbum(albumId: Long) {
        _selectedAlbumId.value = albumId
    }

    fun activateAlbum(albumId: Long) {
        viewModelScope.launch {
            repository.setActiveAlbum(albumId)
            _selectedAlbumId.value = albumId
            refreshQueueSnapshot()
        }
    }

    fun createAlbum(name: String, target: WallpaperTarget) {
        viewModelScope.launch {
            val id = repository.createAlbum(name = name, activate = target == WallpaperTarget.HOME)
            if (target == WallpaperTarget.LOCK) setLockScreenAlbumId(id)
            _selectedAlbumId.value = id
            refreshQueueSnapshot()
        }
    }

    fun renameSelectedAlbum(newName: String) {
        val albumId = _selectedAlbumId.value ?: return
        viewModelScope.launch {
            repository.renameAlbum(albumId, newName)
        }
    }

    fun deleteSelectedAlbum() {
        val albumId = _selectedAlbumId.value ?: return
        viewModelScope.launch {
            val (nextActive, backup) = repository.deleteAlbumWithBackup(albumId)
            _selectedAlbumId.value = nextActive.id
            selectCurrentLiveMediaForEditing()
            refreshQueueSnapshot()
            if (backup != null) {
                showUndoDeletePrompt(
                    message = app.getString(R.string.snackbar_album_deleted, backup.album.name),
                    backup = backup,
                )
            }
        }
    }

    fun addFolderToSelectedAlbum(treeUri: Uri) {
        val albumId = _selectedAlbumId.value ?: return
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                val result = repository.addFolderSource(albumId, treeUri, includeSubfolders = true)
                refreshPersistedReadUris()
                _lastSyncSummary.value = formatSyncMessage(result, showWhenZero = true)
                if (_editingMedia.value == null) {
                    selectCurrentLiveMediaForEditing()
                }
                refreshQueueSnapshot()
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun addFilesToSelectedAlbum(fileUris: List<Uri>) {
        val albumId = _selectedAlbumId.value ?: return
        if (fileUris.isEmpty()) return
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                val result = repository.addFileSources(albumId, fileUris)
                refreshPersistedReadUris()
                _lastSyncSummary.value = formatSyncMessage(result, showWhenZero = true)
                if (_editingMedia.value == null) {
                    selectCurrentLiveMediaForEditing()
                }
                refreshQueueSnapshot()
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun toggleIncludeSubfolders(source: AlbumSourceEntity, include: Boolean) {
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                val result = repository.setSourceIncludeSubfolders(source, include)
                _lastSyncSummary.value = formatSyncMessage(result, showWhenZero = true)
                reconcileEditingMediaIfDeleted()
                refreshQueueSnapshot()
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun removeSource(source: AlbumSourceEntity) {
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                val (result, backup) = repository.removeSourceWithBackup(source)
                _lastSyncSummary.value = formatSyncMessage(result, showWhenZero = true)
                reconcileEditingMediaIfDeleted()
                refreshQueueSnapshot()
                val messageRes = if (source.sourceType == SourceType.FOLDER) {
                    R.string.snackbar_folder_deleted
                } else {
                    R.string.snackbar_file_deleted
                }
                showUndoDeletePrompt(
                    message = app.getString(messageRes, source.displayName),
                    backup = backup,
                )
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun undoPendingDelete() {
        val current = _undoDeletePrompt.value ?: return
        undoDeleteTimeoutJob?.cancel()
        undoDeleteTimeoutJob = null
        _undoDeletePrompt.value = null

        viewModelScope.launch {
            _isSyncing.value = true
            try {
                val restoredAlbumId = repository.restoreDeletedBackup(current.backup)
                _selectedAlbumId.value = restoredAlbumId
                refreshQueueSnapshot()
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun dismissUndoDeletePrompt() {
        val current = _undoDeletePrompt.value ?: return
        undoDeleteTimeoutJob?.cancel()
        undoDeleteTimeoutJob = null
        _undoDeletePrompt.value = null
        viewModelScope.launch {
            repository.commitDeletionCleanup(current.backup)
            refreshPersistedReadUris()
        }
    }

    fun refreshPersistedReadUris() {
        _persistedReadUris.value = repository.getPersistedReadUriSet()
    }

    fun reauthorizeSource(source: AlbumSourceEntity, newUri: Uri) {
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                val result = repository.reauthorizeSource(source, newUri)
                refreshPersistedReadUris()
                _lastSyncSummary.value = formatSyncMessage(result, showWhenZero = true)
                selectCurrentLiveMediaForEditing()
                refreshQueueSnapshot()
            } finally {
                _isSyncing.value = false
            }
        }
    }

    // --- Backup Export & Import ---

    fun exportFullBackupToUri(uri: Uri) {
        viewModelScope.launch {
            _isBackupBusy.value = true
            try {
                val doc = repository.buildFullBackupDocument()
                val res = repository.writeBackupToUri(uri, doc)
                res.onSuccess { byteCount ->
                    val totalOverrides = doc.albums.sumOf { it.mediaOverrides.size }
                    val totalSources = doc.albums.sumOf { it.sources.size }
                    val sizeKb = app.getString(
                        R.string.backup_size_kb,
                        String.format(Locale.getDefault(), "%.1f", byteCount / 1024.0),
                    )
                    _backupFeedback.value = BackupFeedbackDialogState(
                        title = app.getString(R.string.backup_export_full_title),
                        message = app.getString(
                            R.string.backup_export_full_message,
                            sizeKb,
                            doc.albums.size,
                            totalSources,
                            totalOverrides,
                        ),
                    )
                }.onFailure { err ->
                    _backupFeedback.value = BackupFeedbackDialogState(
                        title = app.getString(R.string.backup_export_error_title),
                        message = err.message?.takeIf { it.isNotBlank() }
                            ?: app.getString(R.string.backup_export_error_default),
                    )
                }
            } finally {
                _isBackupBusy.value = false
            }
        }
    }

    fun exportSelectedAlbumToUri(uri: Uri) {
        val albumId = _selectedAlbumId.value ?: return
        viewModelScope.launch {
            _isBackupBusy.value = true
            try {
                val doc = repository.buildSingleAlbumBackupDocument(albumId)
                if (doc == null) {
                    _backupFeedback.value = BackupFeedbackDialogState(
                        title = app.getString(R.string.backup_export_error_title),
                        message = app.getString(R.string.backup_export_album_not_found),
                    )
                    return@launch
                }
                val res = repository.writeBackupToUri(uri, doc)
                res.onSuccess { byteCount ->
                    val album = doc.albums.first()
                    val sizeKb = app.getString(
                        R.string.backup_size_kb,
                        String.format(Locale.getDefault(), "%.1f", byteCount / 1024.0),
                    )
                    _backupFeedback.value = BackupFeedbackDialogState(
                        title = app.getString(R.string.backup_export_album_title),
                        message = app.getString(
                            R.string.backup_export_album_message,
                            album.name,
                            sizeKb,
                            album.sources.size,
                            album.mediaOverrides.size,
                        ),
                    )
                }.onFailure { err ->
                    _backupFeedback.value = BackupFeedbackDialogState(
                        title = app.getString(R.string.backup_export_error_title),
                        message = err.message?.takeIf { it.isNotBlank() }
                            ?: app.getString(R.string.backup_export_album_error_default),
                    )
                }
            } finally {
                _isBackupBusy.value = false
            }
        }
    }

    fun inspectBackupUriForImport(uri: Uri) {
        viewModelScope.launch {
            _isBackupBusy.value = true
            try {
                val res = repository.readBackupFromUri(uri)
                res.onSuccess { doc ->
                    _pendingImportDocument.value = doc
                }.onFailure { err ->
                    val message = if (err is IllegalStateException && !err.message.isNullOrBlank()) {
                        err.message!!
                    } else {
                        app.getString(R.string.backup_invalid_file_message)
                    }
                    _backupFeedback.value = BackupFeedbackDialogState(
                        title = app.getString(R.string.backup_invalid_file_title),
                        message = message,
                    )
                }
            } finally {
                _isBackupBusy.value = false
            }
        }
    }

    fun cancelPendingImport() {
        _pendingImportDocument.value = null
    }

    fun confirmPendingImport(
        importSettings: Boolean,
        importAlbums: Boolean,
        mode: BackupImportMode,
    ) {
        val doc = _pendingImportDocument.value ?: return
        _pendingImportDocument.value = null
        viewModelScope.launch {
            _isBackupBusy.value = true
            _isSyncing.value = true
            try {
                val result: BackupImportResult = repository.importBackup(
                    document = doc,
                    importSettings = importSettings,
                    importAlbums = importAlbums,
                    mode = mode,
                )
                refreshPersistedReadUris()
                result.primaryAlbumId?.let { _selectedAlbumId.value = it }
                selectCurrentLiveMediaForEditing()
                refreshQueueSnapshot()

                val lines = ArrayList<String>()
                if (result.restoredSettings) {
                    lines.add(app.getString(R.string.backup_import_line_settings))
                }
                if (result.importedAlbumCount > 0) {
                    lines.add(app.getString(R.string.backup_import_line_albums, result.importedAlbumCount))
                }
                if (result.appliedOverridesNow > 0) {
                    lines.add(app.getString(R.string.backup_import_line_overrides_applied, result.appliedOverridesNow))
                }
                if (result.sourcesNeedingReauth > 0) {
                    lines.add(app.getString(R.string.backup_import_line_sources_reauth, result.sourcesNeedingReauth))
                }
                if (result.pendingOverridesCount > 0) {
                    lines.add(app.getString(R.string.backup_import_line_overrides_pending, result.pendingOverridesCount))
                }
                if (lines.isEmpty()) {
                    lines.add(app.getString(R.string.backup_import_line_empty))
                }

                _backupFeedback.value = BackupFeedbackDialogState(
                    title = app.getString(R.string.backup_import_done_title),
                    message = lines.joinToString("\n"),
                    showGoToAlbumsAction = result.sourcesNeedingReauth > 0 || result.importedAlbumCount > 0,
                )
            } catch (e: Exception) {
                _backupFeedback.value = BackupFeedbackDialogState(
                    title = app.getString(R.string.backup_import_error_title),
                    message = e.message?.takeIf { it.isNotBlank() }
                        ?: app.getString(R.string.backup_import_error_default),
                )
            } finally {
                _isBackupBusy.value = false
                _isSyncing.value = false
            }
        }
    }

    fun dismissBackupFeedback() {
        _backupFeedback.value = null
    }

    private fun showUndoDeletePrompt(message: String, backup: DeletedBackup) {
        // Commit any previous pending deletion before replacing it
        _undoDeletePrompt.value?.let { old ->
            undoDeleteTimeoutJob?.cancel()
            viewModelScope.launch { repository.commitDeletionCleanup(old.backup) }
        }

        val prompt = UndoDeletePrompt(
            token = SystemClock.uptimeMillis(),
            message = message,
            backup = backup,
        )
        _undoDeletePrompt.value = prompt
        undoDeleteTimeoutJob = viewModelScope.launch {
            delay(5_000L)
            if (_undoDeletePrompt.value?.token == prompt.token) {
                _undoDeletePrompt.value = null
                repository.commitDeletionCleanup(prompt.backup)
            }
        }
    }

    private suspend fun reconcileEditingMediaIfDeleted() {
        val editing = _editingMedia.value ?: return
        if (repository.getMediaById(editing.id) == null) {
            selectCurrentLiveMediaForEditing()
        }
    }

    fun refreshSelectedAlbum() {
        val albumId = _selectedAlbumId.value ?: return
        viewModelScope.launch {
            runSync(albumId, showWhenZero = true)
            refreshQueueSnapshot()
        }
    }

    fun reportProblem(message: String) = emitActionFeedback(message)

    fun reportSyncNote(message: String) {
        _lastSyncSummary.value = message
    }

    // --- Queue ---

    fun refreshQueueSnapshot() {
        viewModelScope.launch {
            _queueSnapshot.value = repository.getQueueSnapshot()
        }
    }

    fun jumpToQueuePosition(position: Int) {
        commandBus.send(WallpaperCommand.JumpToQueuePosition(position))
        viewModelScope.launch {
            delay(120L)
            refreshQueueSnapshot()
        }
    }

    fun reshuffleUpcomingQueue() {
        viewModelScope.launch {
            repository.reshuffleUpcomingActiveAlbum(forceFullCycle = false)
            refreshQueueSnapshot()
        }
    }

    fun toggleMediaFavorite(mediaId: Long) {
        viewModelScope.launch {
            repository.toggleMediaFavorite(mediaId)
            val editing = _editingMedia.value
            if (editing != null && editing.id == mediaId) {
                repository.getMediaById(mediaId)?.let { _editingMedia.value = it }
            }
            refreshQueueSnapshot()
        }
    }

    fun setFavoriteWeight(albumId: Long, weight: Int) {
        viewModelScope.launch {
            repository.updateFavoriteWeight(albumId, weight)
            refreshQueueSnapshot()
        }
    }

    // --- Framing Editor & Multi-step Undo ---

    /**
     * Called with the wallpaper of the phone whenever the app is in front.
     * @param isComingBack the app was just brought to the front, so the user is done with the photo left open.
     */
    fun onWallpaperSeen(mediaId: Long?, isEditorOpen: Boolean, isComingBack: Boolean) {
        if (mediaId == null) return
        val hasChanged = lastSeenWallpaperId != null && lastSeenWallpaperId != mediaId
        lastSeenWallpaperId = mediaId
        // Going through the photos not set yet is a series of its own
        if (!hasChanged || !isEditorOpen || _editorOnlyUnframed.value) return
        val isSettled = isComingBack && SystemClock.uptimeMillis() - lastEditAtMs >= EDIT_SETTLED_MS
        val isBusy = isMediaEdited.value && !isSettled
        viewModelScope.launch {
            val wallpaper = repository.getMediaById(mediaId)
            if (EditorNavigation.followsWallpaper(_editingMedia.value, isBusy, wallpaper)) followWallpaper()
        }
    }

    /** Gives up if the photo is edited while the wallpaper is loading. */
    private fun followWallpaper() {
        val startedAtMs = SystemClock.uptimeMillis()
        openInEditor(
            requestedId = null,
            isStillWanted = { lastEditAtMs < startedAtMs },
            // An untouched photo is not worth coming back to
            returnPoint = { left -> if (isMediaEdited.value) left else _returnPoint.value },
        ) { findCurrentLiveMedia() }
    }

    private fun emitActionFeedback(message: String, onUndo: (() -> Unit)? = null) {
        actionFeedbackTimeoutJob?.cancel()
        val token = ++actionFeedbackSeq
        _actionFeedback.value = ActionFeedback(token = token, message = message, onUndo = onUndo)
        actionFeedbackTimeoutJob = viewModelScope.launch {
            delay(if (onUndo != null) UNDOABLE_FEEDBACK_DURATION_MS else ACTION_FEEDBACK_DURATION_MS)
            if (_actionFeedback.value?.token == token) {
                _actionFeedback.value = null
            }
        }
    }

    fun dismissActionFeedback() {
        actionFeedbackTimeoutJob?.cancel()
        actionFeedbackTimeoutJob = null
        _actionFeedback.value = null
    }

    fun selectMediaForEditing(media: MediaItemEntity) {
        openInEditor(media.id) { repository.getMediaById(media.id) ?: media }
    }

    private fun selectQueueIndexForEditing(index: Int, media: MediaItemEntity, returnPoint: ReturnPoint?) {
        _editorQueueAnchor.value = index
        openInEditor(media.id, keepsQueueAnchor = true, returnPoint = { returnPoint }) {
            repository.getMediaById(media.id) ?: media
        }
    }

    fun selectCurrentLiveMediaForEditing() {
        openInEditor(requestedId = null) { findCurrentLiveMedia() }
    }

    /** From within the editor, where one tap must lead back to the photo that was open. */
    fun jumpToCurrentWallpaper() {
        openInEditor(requestedId = null, returnPoint = { it }) { findCurrentLiveMedia() }
    }

    fun returnToLeftMedia() {
        _returnPoint.value?.let { returnTo(it) }
    }

    private fun returnTo(point: ReturnPoint) {
        filterOrigin = null
        _editorOnlyUnframed.value = point.onlyUnframed
        _editorQueueAnchor.value = point.queueAnchor
        openInEditor(point.mediaId, keepsQueueAnchor = true, restored = point) {
            repository.getMediaById(point.mediaId) ?: findCurrentLiveMedia()
        }
    }

    private fun currentReturnPoint(): ReturnPoint? = _editingMedia.value?.let { media ->
        ReturnPoint(
            mediaId = media.id,
            queueAnchor = _editorQueueAnchor.value,
            onlyUnframed = _editorOnlyUnframed.value,
            config = _draftVisualConfig.value.let { it.framing to it.filters },
            opened = openedState,
            undo = draftUndoStack.toList(),
            redo = draftRedoStack.toList(),
        )
    }

    private suspend fun findCurrentLiveMedia(): MediaItemEntity? =
        runtimeStatus.value.currentMediaId?.let { repository.getMediaById(it) }
            ?: repository.getCurrentOrStartActiveMedia()
            ?: selectedAlbumMedia.value.firstOrNull()

    /** The current wallpaper comes first, as when coming back to the app, with the way back to the photo left open. */
    private suspend fun openLastPlaceInEditor(leftMediaId: Long?) {
        val left = leftMediaId?.let { repository.getMediaById(it) }
        val followsWallpaper = left == null || left.albumId == repository.getActiveAlbumId()
        openInEditor(requestedId = null) { if (followsWallpaper) findCurrentLiveMedia() else left }
        selectionJob?.join()
        if (left != null && _editingMedia.value?.id != left.id) {
            val config = repository.resolveVisualConfig(left, repository.settingsFlow.first())
            _returnPoint.value = ReturnPoint(
                mediaId = left.id,
                queueAnchor = _editorQueueAnchor.value,
                onlyUnframed = false,
                config = config.framing to config.filters,
                opened = OpenedState(config.framing to config.filters, left.framingOverrideJson, left.filterOverrideJson),
                undo = emptyList(),
                redo = emptyList(),
            )
        }
    }

    /** Saves what is pending, then loads another media. A quicker request replaces the one still loading. */
    private fun openInEditor(
        requestedId: Long?,
        keepsQueueAnchor: Boolean = false,
        isStillWanted: () -> Boolean = { true },
        restored: ReturnPoint? = null,
        returnPoint: (left: ReturnPoint?) -> ReturnPoint? = { null },
        find: suspend () -> MediaItemEntity?,
    ) {
        pendingSelectionId = requestedId
        selectionJob?.cancel()
        selectionJob = viewModelScope.launch {
            flushDraft()?.join()
            val media = find()
            val currentSettings = repository.settingsFlow.first()
            val resolved = if (media != null) {
                repository.resolveVisualConfig(media, currentSettings)
            } else {
                EffectiveVisualConfig(currentSettings.globalFraming, currentSettings.globalFilters)
            }
            val queuePosition = if (media != null && !keepsQueueAnchor) {
                repository.getQueuePosition(media.albumId)
            } else {
                null
            }
            if (!isStillWanted()) return@launch
            // Edits made on the previous media while this one was loading
            flushDraft()
            val previousId = _editingMedia.value?.id
            if (previousId != null && previousId != media?.id) _previousEditedMediaId.value = previousId
            _returnPoint.value = returnPoint(currentReturnPoint())?.takeIf { it.mediaId != media?.id }
            if (!keepsQueueAnchor) filterOrigin = null
            isMediaEdited.value = false
            if (queuePosition != null) _editorQueueAnchor.value = queuePosition
            _editingMedia.value = media
            pendingSelectionId = null
            resetDraftTo(media, resolved)
            if (restored != null && restored.mediaId == media?.id) restoreHistory(restored)
        }
    }

    private fun restoreHistory(point: ReturnPoint) {
        // Undoing makes no sense if the settings were changed from elsewhere in the meantime
        if (_draftVisualConfig.value.let { it.framing to it.filters } != point.config) return
        openedState = point.opened
        draftUndoStack.addAll(point.undo)
        draftRedoStack.addAll(point.redo)
        _undoCount.value = draftUndoStack.size
        _redoCount.value = draftRedoStack.size
        isMediaEdited.value = draftUndoStack.isNotEmpty()
    }

    /** Makes [resolved], the stored state of [media], the starting point of the editor. */
    private fun resetDraftTo(media: MediaItemEntity?, resolved: EffectiveVisualConfig) {
        clearUndoHistory(resolved.framing, resolved.filters)
        openedState = OpenedState(
            config = resolved.framing to resolved.filters,
            framingJson = media?.framingOverrideJson,
            filterJson = media?.filterOverrideJson,
        )
        _draftVisualConfig.value = resolved
    }

    /** Turning it off again leads back to the photo that was open, unless another one was edited meanwhile. */
    fun setEditorOnlyUnframed(enabled: Boolean) {
        if (_editorOnlyUnframed.value == enabled) return
        val origin = if (enabled) currentReturnPoint() else filterOrigin
        filterOrigin = origin.takeIf { enabled }
        _editorOnlyUnframed.value = enabled
        val current = _editingMedia.value ?: return
        if (enabled) {
            if (EditorNavigation.isFramed(current)) goToNeighborMedia(forward = true, returnPoint = origin)
        } else if (origin != null && (selectionJob?.isActive == true || current.id != origin.mediaId)) {
            returnTo(origin)
        }
    }

    fun goToNeighborMedia(forward: Boolean) = goToNeighborMedia(forward, returnPoint = null)

    private fun goToNeighborMedia(forward: Boolean, returnPoint: ReturnPoint?) {
        val queue = editorQueue.value
        val currentId = pendingSelectionId ?: _editingMedia.value?.id
        val index = EditorNavigation.neighborInQueue(
            queue = queue,
            current = EditorNavigation.occurrenceNear(queue, currentId, _editorQueueAnchor.value),
            forward = forward,
            onlyUnframed = _editorOnlyUnframed.value,
        ) ?: return
        selectQueueIndexForEditing(index, queue[index], returnPoint)
    }

    /** Everything back to zero (framing, crop and effects), as a single undoable step. */
    fun resetWholeDraft() = changeDraft(FramingConfig(), FilterConfig(), isContinuousGesture = false)

    /** Framing, crop and effects of [media], as a single undoable step. */
    fun copySettingsFrom(media: MediaItemEntity) {
        viewModelScope.launch {
            val source = repository.getMediaById(media.id) ?: return@launch
            val copied = repository.resolveVisualConfig(source, settings.value)
            changeDraft(
                framing = copied.framing.withTrimmingOf(_draftVisualConfig.value.framing),
                filters = copied.filters,
                isContinuousGesture = false,
            )
        }
    }

    fun copySettingsTo(mediaIds: Set<Long>) {
        val draft = _draftVisualConfig.value
        if (mediaIds.isEmpty()) return
        viewModelScope.launch {
            val previous = repository.copyVisualConfigToMedia(mediaIds, draft.framing, draft.filters)
            emitActionFeedback(
                message = app.resources.getQuantityString(
                    R.plurals.feedback_settings_copied,
                    mediaIds.size,
                    mediaIds.size,
                ),
                onUndo = { viewModelScope.launch { repository.restoreCustomizations(previous) } },
            )
        }
    }

    fun updateDraftFraming(framing: FramingConfig, isContinuousGesture: Boolean = false) =
        changeDraft(framing, _draftVisualConfig.value.filters, isContinuousGesture)

    fun updateDraftFilters(filters: FilterConfig, isContinuousGesture: Boolean = false) =
        changeDraft(_draftVisualConfig.value.framing, filters, isContinuousGesture)

    private fun changeDraft(framing: FramingConfig, filters: FilterConfig, isContinuousGesture: Boolean) {
        val current = _draftVisualConfig.value
        if (current.framing == framing && current.filters == filters) return
        recordUndoCheckpoint(current.framing, current.filters, isContinuousGesture)
        draftRedoStack.clear()
        _redoCount.value = 0
        showDraft(framing, filters)
    }

    private fun showDraft(framing: FramingConfig, filters: FilterConfig) {
        _draftVisualConfig.value = _draftVisualConfig.value.copy(framing = framing, filters = filters)
        _hasUnsavedDraftChanges.value = (framing to filters) != savedDraftBaseline
        // Undoing everything makes it an untouched media again
        isMediaEdited.value = draftUndoStack.isNotEmpty()
        lastEditAtMs = SystemClock.uptimeMillis()
        filterOrigin = null
        autoSaveJob?.cancel()
        autoSaveJob = viewModelScope.launch {
            delay(AUTO_SAVE_DELAY_MS)
            flushDraft()
        }
    }

    /** Saves pending edits right away. @return the running save, if any. */
    fun flushDraft(): Job? {
        val media = _editingMedia.value
        if (media == null || !_hasUnsavedDraftChanges.value) return lastSaveJob
        val config = _draftVisualConfig.value.let { it.framing to it.filters }
        val opened = openedState
        savedDraftBaseline = config
        _hasUnsavedDraftChanges.value = false
        return viewModelScope.launch {
            // Must complete even when the screen is being closed
            withContext(NonCancellable) {
                saveMutex.withLock {
                    if (opened != null && config == opened.config) {
                        repository.restoreMediaVisualOverride(media.id, opened.framingJson, opened.filterJson)
                    } else {
                        repository.saveMediaVisualOverride(media.id, config.first, config.second)
                    }
                    val updated = repository.getMediaById(media.id)
                    if (updated != null && _editingMedia.value?.id == media.id) _editingMedia.value = updated
                }
            }
        }.also { lastSaveJob = it }
    }

    fun undoLastDraftEdit() = stepThroughHistory(from = draftUndoStack, to = draftRedoStack)

    fun redoLastDraftEdit() = stepThroughHistory(from = draftRedoStack, to = draftUndoStack)

    private fun stepThroughHistory(
        from: ArrayDeque<Pair<FramingConfig, FilterConfig>>,
        to: ArrayDeque<Pair<FramingConfig, FilterConfig>>,
    ) {
        if (from.isEmpty()) return
        val current = _draftVisualConfig.value
        if (to.size >= MAX_UNDO_STEPS) to.removeFirst()
        to.addLast(current.framing to current.filters)
        val (framing, filters) = from.removeLast()
        lastContinuousUndoStampMs = 0L
        _undoCount.value = draftUndoStack.size
        _redoCount.value = draftRedoStack.size
        showDraft(framing, filters)
    }

    private fun recordUndoCheckpoint(
        framing: FramingConfig,
        filters: FilterConfig,
        isContinuousGesture: Boolean,
    ) {
        val now = SystemClock.uptimeMillis()
        val shouldRecord = if (isContinuousGesture) {
            (now - lastContinuousUndoStampMs) > CONTINUOUS_UNDO_DEBOUNCE_MS
        } else {
            true
        }
        if (isContinuousGesture) {
            lastContinuousUndoStampMs = now
        } else {
            lastContinuousUndoStampMs = 0L
        }
        if (!shouldRecord) return

        val last = draftUndoStack.lastOrNull()
        if (last == null || last.first != framing || last.second != filters) {
            if (draftUndoStack.size >= MAX_UNDO_STEPS) {
                draftUndoStack.removeFirst()
            }
            draftUndoStack.addLast(framing to filters)
            _undoCount.value = draftUndoStack.size
        }
    }

    private fun clearUndoHistory(
        baselineFraming: FramingConfig = FramingConfig(),
        baselineFilters: FilterConfig = FilterConfig(),
    ) {
        draftUndoStack.clear()
        draftRedoStack.clear()
        lastContinuousUndoStampMs = 0L
        _undoCount.value = 0
        _redoCount.value = 0
        savedDraftBaseline = baselineFraming to baselineFilters
        _hasUnsavedDraftChanges.value = false
    }

    /**
     * Places the currently edited media immediately after the current wallpaper (and right before the
     * upcoming one) in the queue without duplicates, and applies it immediately on the desktop.
     */
    fun startFromEditingMediaNow() {
        val media = _editingMedia.value ?: return
        viewModelScope.launch {
            flushDraft()?.join()
            repository.startFromMediaNow(repository.getMediaById(media.id) ?: media)
            delay(120L)
            refreshQueueSnapshot()
            emitActionFeedback(app.getString(R.string.feedback_applied_now))
        }
    }

    /** Back to the settings of the album. Undo brings the customization back. */
    fun resetCurrentMediaOverride() {
        val media = _editingMedia.value ?: return
        viewModelScope.launch {
            flushDraft()?.join()
            val before = _draftVisualConfig.value
            repository.clearMediaVisualOverride(media.id)
            reloadEditedMedia(media.id, undoTo = before)
            emitActionFeedback(app.getString(R.string.feedback_media_override_removed))
        }
    }

    fun applyDraftToSelectedAlbum(clearIndividualOverrides: Boolean) {
        val media = _editingMedia.value
        val albumId = media?.albumId ?: _selectedAlbumId.value ?: return
        val draft = _draftVisualConfig.value
        viewModelScope.launch {
            flushDraft()?.join()
            repository.applyVisualConfigToAlbum(
                albumId = albumId,
                framing = draft.framing,
                filters = draft.filters,
                clearPerMediaOverrides = clearIndividualOverrides,
            )
            if (media != null) reloadEditedMedia(media.id, undoTo = null)
            val message = if (clearIndividualOverrides) {
                app.getString(R.string.feedback_applied_album_overwrite)
            } else {
                app.getString(R.string.feedback_applied_album)
            }
            emitActionFeedback(message)
        }
    }

    /** Reads the edited media again after its stored settings were changed otherwise than by editing it. */
    private suspend fun reloadEditedMedia(mediaId: Long, undoTo: EffectiveVisualConfig?) {
        val updated = repository.getMediaById(mediaId) ?: return
        val resolved = repository.resolveVisualConfig(updated, repository.settingsFlow.first())
        if (_editingMedia.value?.id != mediaId) return
        _editingMedia.value = updated
        resetDraftTo(updated, resolved)
        if (undoTo != null) {
            recordUndoCheckpoint(undoTo.framing, undoTo.filters, isContinuousGesture = false)
            isMediaEdited.value = true
        }
    }

    fun saveDraftAsGlobalDefault() {
        val draft = _draftVisualConfig.value
        viewModelScope.launch {
            flushDraft()?.join()
            repository.saveGlobalVisualConfig(draft.framing, draft.filters)
            emitActionFeedback(app.getString(R.string.feedback_saved_global_default))
        }
    }

    // --- Playback & Settings ---

    fun skipNext() {
        commandBus.send(WallpaperCommand.Next)
    }

    fun skipPrevious() {
        commandBus.send(WallpaperCommand.Previous)
    }

    fun toggleTimerPaused() {
        val now = SystemClock.uptimeMillis()
        if (now - lastPauseToggleUptimeMs < PAUSE_TOGGLE_DEBOUNCE_MS) return
        lastPauseToggleUptimeMs = now

        val status = runtimeStatus.value
        val currentlyPaused = if (status.isServiceRunning || hasLocalPauseOverride) {
            status.isEffectivelyPaused
        } else {
            status.isEffectivelyPaused || settings.value.isTimerPaused
        }
        val targetPaused = !currentlyPaused
        hasLocalPauseOverride = true

        commandBus.updateStatus {
            it.copy(
                isTimerPaused = targetPaused,
                isVideoPaused = targetPaused,
            )
        }
        commandBus.send(WallpaperCommand.SetTimerPaused(targetPaused))

        pausePersistJob?.cancel()
        pausePersistJob = viewModelScope.launch {
            settingsRepository.setTimerPaused(targetPaused)
        }
    }

    fun setTimerIntervalSeconds(seconds: Int) {
        viewModelScope.launch {
            settingsRepository.setTimerIntervalSeconds(seconds)
        }
    }

    fun setLongVideoBehavior(behavior: LongVideoBehavior) {
        viewModelScope.launch {
            settingsRepository.setLongVideoBehavior(behavior)
        }
    }

    fun setTransitionMode(mode: TransitionMode) {
        viewModelScope.launch {
            settingsRepository.setTransitionMode(mode)
        }
    }

    fun setTransitionDurationMs(durationMs: Int) {
        viewModelScope.launch {
            settingsRepository.setTransitionDurationMs(durationMs)
        }
    }

    fun setPlayVideoOnLockScreen(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setPlayVideoOnLockScreen(enabled)
        }
    }

    fun setLockScreenAlbumId(albumId: Long?) {
        viewModelScope.launch {
            settingsRepository.setLockScreenAlbumId(albumId)
            if (albumId != null) {
                repository.syncAlbumIfNeverScanned(albumId)
            }
            commandBus.send(WallpaperCommand.ReloadActiveAlbum)
        }
    }

    fun setLockScreenRotationMode(mode: LockScreenRotationMode) {
        viewModelScope.launch {
            settingsRepository.setLockScreenRotationMode(mode)
        }
    }

    fun setSingleTapPauseVideo(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setSingleTapPauseVideo(enabled)
        }
    }

    fun setEdgeHoldSpeed2x(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setEdgeHoldSpeed2x(enabled)
        }
    }

    fun setDoubleTapNext(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setDoubleTapNext(enabled)
        }
    }

    fun setTripleTapPrevious(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setTripleTapPrevious(enabled)
        }
    }

    fun setReshuffleOnServiceRestart(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setReshuffleOnServiceRestart(enabled)
        }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch {
            settingsRepository.setThemeMode(mode)
        }
    }

    fun setUseDynamicColor(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setUseDynamicColor(enabled)
        }
    }

    fun setColorPalette(palette: AppColorPalette) {
        viewModelScope.launch {
            settingsRepository.setColorPalette(palette)
        }
    }

    private suspend fun runSync(albumId: Long, showWhenZero: Boolean, isAutomatic: Boolean = false) {
        _isSyncing.value = true
        try {
            val result = repository.syncAlbum(albumId, isAutomatic)
            val msg = formatSyncMessage(result, showWhenZero = showWhenZero)
            if (msg != null) {
                _lastSyncSummary.value = msg
            }
        } finally {
            _isSyncing.value = false
        }
    }

    private fun formatSyncMessage(result: SyncResult, showWhenZero: Boolean): String? {
        val parts = ArrayList<String>()
        if (result.addedPhotos > 0 && result.addedVideos > 0) {
            parts.add(
                app.getString(
                    R.string.sync_new_media_both,
                    result.totalAdded,
                    result.addedPhotos,
                    result.addedVideos,
                )
            )
        } else if (result.addedPhotos > 0) {
            val resId = if (result.addedPhotos > 1) R.string.sync_new_photos_many else R.string.sync_new_photos_one
            parts.add(app.getString(resId, result.addedPhotos))
        } else if (result.addedVideos > 0) {
            val resId = if (result.addedVideos > 1) R.string.sync_new_videos_many else R.string.sync_new_videos_one
            parts.add(app.getString(resId, result.addedVideos))
        }

        if (result.removedCount > 0) {
            val resId = if (result.removedCount > 1) R.string.sync_removed_many else R.string.sync_removed_one
            parts.add(app.getString(resId, result.removedCount))
        }

        if (result.unavailableSourceCount > 0) {
            parts.add(
                app.resources.getQuantityString(
                    R.plurals.sync_sources_unavailable,
                    result.unavailableSourceCount,
                    result.unavailableSourceCount,
                )
            )
        }

        return when {
            parts.isNotEmpty() -> app.getString(
                R.string.sync_summary_with_total,
                parts.joinToString(" · "),
                result.totalCount,
            )
            showWhenZero -> app.getString(R.string.sync_up_to_date, result.totalCount)
            else -> null
        }
    }

    companion object {
        /** Names given to the first album before 1.5.1, in both languages. */
        private val LEGACY_DEFAULT_ALBUM_NAMES = setOf("Mon album", "My Album")

        private const val MAX_UNDO_STEPS = 30
        private const val CONTINUOUS_UNDO_DEBOUNCE_MS = 450L
        private const val PAUSE_TOGGLE_DEBOUNCE_MS = 300L
        private const val ACTION_FEEDBACK_DURATION_MS = 2_200L
        private const val UNDOABLE_FEEDBACK_DURATION_MS = 6_000L
        private const val AUTO_SAVE_DELAY_MS = 600L

        /** A quick look outside the app right after an edit does not end the work on the photo. */
        private const val EDIT_SETTLED_MS = 5_000L
    }
}
