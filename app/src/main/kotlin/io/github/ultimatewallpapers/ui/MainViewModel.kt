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
import io.github.ultimatewallpapers.data.model.ConfigOrigin
import io.github.ultimatewallpapers.data.model.EffectiveVisualConfig
import io.github.ultimatewallpapers.data.model.FilterConfig
import io.github.ultimatewallpapers.data.model.FramingConfig
import io.github.ultimatewallpapers.data.model.LockScreenRotationMode
import io.github.ultimatewallpapers.data.model.LongVideoBehavior
import io.github.ultimatewallpapers.data.model.SourceType
import io.github.ultimatewallpapers.data.model.SyncResult
import io.github.ultimatewallpapers.data.model.TransitionMode
import io.github.ultimatewallpapers.data.repository.DeletedBackup
import io.github.ultimatewallpapers.data.repository.QueueSnapshot
import io.github.ultimatewallpapers.wallpaper.WallpaperCommand
import io.github.ultimatewallpapers.wallpaper.WallpaperRuntimeStatus
import java.util.Locale
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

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

    private val _hasUnsavedDraftChanges = MutableStateFlow(false)
    val hasUnsavedDraftChanges: StateFlow<Boolean> = _hasUnsavedDraftChanges.asStateFlow()

    private val _isManuallyPickedMedia = MutableStateFlow(false)
    val isManuallyPickedMedia: StateFlow<Boolean> = _isManuallyPickedMedia.asStateFlow()

    // Floating ~5s info notice when wallpaper changes in background while editing
    private val _editProtectedNoticeToken = MutableStateFlow<Long?>(null)
    val editProtectedNoticeToken: StateFlow<Long?> = _editProtectedNoticeToken.asStateFlow()
    private var editNoticeTimeoutJob: Job? = null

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
            _selectedAlbumId.value = active.id
            // Sync folders on app open without modifying the queue order
            runSync(active.id, showWhenZero = false)
            selectCurrentLiveMediaForEditing()
            refreshQueueSnapshot()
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

    fun createAlbum(name: String) {
        viewModelScope.launch {
            val id = repository.createAlbum(name = name, activate = true)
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

    fun setFavoriteWeight(weight: Int) {
        viewModelScope.launch {
            repository.updateFavoriteWeight(weight)
            refreshQueueSnapshot()
        }
    }

    // --- Framing Editor & Multi-step Undo ---

    fun notifyEditModeProtectedOnResume() {
        editNoticeTimeoutJob?.cancel()
        val token = SystemClock.uptimeMillis()
        _editProtectedNoticeToken.value = token
        editNoticeTimeoutJob = viewModelScope.launch {
            delay(5_000L)
            if (_editProtectedNoticeToken.value == token) {
                _editProtectedNoticeToken.value = null
            }
        }
    }

    fun dismissEditProtectedNotice() {
        editNoticeTimeoutJob?.cancel()
        editNoticeTimeoutJob = null
        _editProtectedNoticeToken.value = null
    }

    private fun emitActionFeedback(message: String) {
        actionFeedbackTimeoutJob?.cancel()
        val token = ++actionFeedbackSeq
        _actionFeedback.value = ActionFeedback(token = token, message = message)
        actionFeedbackTimeoutJob = viewModelScope.launch {
            delay(ACTION_FEEDBACK_DURATION_MS)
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
        viewModelScope.launch {
            val fresh = repository.getMediaById(media.id) ?: media
            val resolved = repository.resolveVisualConfig(fresh, settings.value)
            clearUndoHistory(resolved.framing, resolved.filters)
            _isManuallyPickedMedia.value = true
            _editingMedia.value = fresh
            _draftVisualConfig.value = resolved
            dismissEditProtectedNotice()
        }
    }

    fun selectCurrentLiveMediaForEditing() {
        viewModelScope.launch {
            val liveId = runtimeStatus.value.currentMediaId
            val liveMedia = if (liveId != null) repository.getMediaById(liveId) else null
            val fallback = liveMedia
                ?: repository.getCurrentOrStartActiveMedia()
                ?: selectedAlbumMedia.value.firstOrNull()
            val resolved = if (fallback != null) {
                repository.resolveVisualConfig(fallback, settings.value)
            } else {
                EffectiveVisualConfig(settings.value.globalFraming, settings.value.globalFilters)
            }
            clearUndoHistory(resolved.framing, resolved.filters)
            _isManuallyPickedMedia.value = false
            _editingMedia.value = fallback
            _draftVisualConfig.value = resolved
            dismissEditProtectedNotice()
        }
    }

    fun updateDraftFraming(framing: FramingConfig, isContinuousGesture: Boolean = false) {
        val current = _draftVisualConfig.value
        if (current.framing == framing) return
        recordUndoCheckpoint(current.framing, current.filters, isContinuousGesture)
        draftRedoStack.clear()
        _redoCount.value = 0
        val next = current.copy(framing = framing)
        _draftVisualConfig.value = next
        _hasUnsavedDraftChanges.value =
            (next.framing != savedDraftBaseline.first || next.filters != savedDraftBaseline.second)
    }

    fun updateDraftFilters(filters: FilterConfig, isContinuousGesture: Boolean = false) {
        val current = _draftVisualConfig.value
        if (current.filters == filters) return
        recordUndoCheckpoint(current.framing, current.filters, isContinuousGesture)
        draftRedoStack.clear()
        _redoCount.value = 0
        val next = current.copy(filters = filters)
        _draftVisualConfig.value = next
        _hasUnsavedDraftChanges.value =
            (next.framing != savedDraftBaseline.first || next.filters != savedDraftBaseline.second)
    }

    fun undoLastDraftEdit() {
        if (draftUndoStack.isEmpty()) return
        val current = _draftVisualConfig.value
        if (draftRedoStack.size >= MAX_UNDO_STEPS) {
            draftRedoStack.removeFirst()
        }
        draftRedoStack.addLast(current.framing to current.filters)
        val (prevFraming, prevFilters) = draftUndoStack.removeLast()
        lastContinuousUndoStampMs = 0L
        _undoCount.value = draftUndoStack.size
        _redoCount.value = draftRedoStack.size
        val next = current.copy(
            framing = prevFraming,
            filters = prevFilters,
        )
        _draftVisualConfig.value = next
        _hasUnsavedDraftChanges.value =
            (next.framing != savedDraftBaseline.first || next.filters != savedDraftBaseline.second)
    }

    fun redoLastDraftEdit() {
        if (draftRedoStack.isEmpty()) return
        val current = _draftVisualConfig.value
        if (draftUndoStack.size >= MAX_UNDO_STEPS) {
            draftUndoStack.removeFirst()
        }
        draftUndoStack.addLast(current.framing to current.filters)
        val (nextFraming, nextFilters) = draftRedoStack.removeLast()
        lastContinuousUndoStampMs = 0L
        _undoCount.value = draftUndoStack.size
        _redoCount.value = draftRedoStack.size
        val next = current.copy(
            framing = nextFraming,
            filters = nextFilters,
        )
        _draftVisualConfig.value = next
        _hasUnsavedDraftChanges.value =
            (next.framing != savedDraftBaseline.first || next.filters != savedDraftBaseline.second)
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

    fun saveDraftForCurrentMedia() {
        val media = _editingMedia.value ?: return
        val draft = _draftVisualConfig.value
        viewModelScope.launch {
            repository.saveMediaVisualOverride(
                mediaId = media.id,
                framing = draft.framing,
                filters = draft.filters,
            )
            val updated = repository.getMediaById(media.id) ?: media
            _editingMedia.value = updated
            savedDraftBaseline = draft.framing to draft.filters
            _hasUnsavedDraftChanges.value = false
            _draftVisualConfig.value = draft.copy(
                framingOrigin = ConfigOrigin.MEDIA,
                filterOrigin = ConfigOrigin.MEDIA,
            )
            emitActionFeedback(app.getString(R.string.feedback_saved_for_media))
        }
    }

    /**
     * Saves any pending edits on the currently edited media, places it immediately after the
     * current wallpaper (and right before the upcoming one) in the queue without duplicates,
     * and applies it immediately on the desktop.
     */
    fun startFromEditingMediaNow() {
        val media = _editingMedia.value ?: return
        val draft = _draftVisualConfig.value
        viewModelScope.launch {
            if (_hasUnsavedDraftChanges.value ||
                draft.framingOrigin == ConfigOrigin.MEDIA ||
                draft.filterOrigin == ConfigOrigin.MEDIA
            ) {
                repository.saveMediaVisualOverride(
                    mediaId = media.id,
                    framing = draft.framing,
                    filters = draft.filters,
                )
            }
            val updated = repository.getMediaById(media.id) ?: media
            repository.startFromMediaNow(updated)
            _editingMedia.value = updated
            _isManuallyPickedMedia.value = false
            savedDraftBaseline = draft.framing to draft.filters
            _hasUnsavedDraftChanges.value = false
            dismissEditProtectedNotice()
            delay(120L)
            refreshQueueSnapshot()
            emitActionFeedback(app.getString(R.string.feedback_applied_now))
        }
    }

    fun resetCurrentMediaOverride() {
        val media = _editingMedia.value ?: return
        val current = _draftVisualConfig.value
        recordUndoCheckpoint(current.framing, current.filters, isContinuousGesture = false)
        draftRedoStack.clear()
        _redoCount.value = 0
        viewModelScope.launch {
            repository.clearMediaVisualOverride(media.id)
            val updated = repository.getMediaById(media.id) ?: media
            val resolved = repository.resolveVisualConfig(updated, settings.value)
            _editingMedia.value = updated
            savedDraftBaseline = resolved.framing to resolved.filters
            _hasUnsavedDraftChanges.value = false
            _draftVisualConfig.value = resolved
            emitActionFeedback(app.getString(R.string.feedback_media_override_removed))
        }
    }

    fun applyDraftToSelectedAlbum(clearIndividualOverrides: Boolean) {
        val albumId = _editingMedia.value?.albumId ?: _selectedAlbumId.value ?: return
        val draft = _draftVisualConfig.value
        viewModelScope.launch {
            repository.applyVisualConfigToAlbum(
                albumId = albumId,
                framing = draft.framing,
                filters = draft.filters,
                clearPerMediaOverrides = clearIndividualOverrides,
            )
            _editingMedia.value?.let { current ->
                val fresh = repository.getMediaById(current.id) ?: current
                val resolved = repository.resolveVisualConfig(fresh, settings.value)
                _editingMedia.value = fresh
                savedDraftBaseline = resolved.framing to resolved.filters
                _hasUnsavedDraftChanges.value = false
                _draftVisualConfig.value = resolved
            }
            val message = if (clearIndividualOverrides) {
                app.getString(R.string.feedback_applied_album_overwrite)
            } else {
                app.getString(R.string.feedback_applied_album)
            }
            emitActionFeedback(message)
        }
    }

    fun saveDraftAsGlobalDefault() {
        val draft = _draftVisualConfig.value
        viewModelScope.launch {
            repository.saveGlobalVisualConfig(draft.framing, draft.filters)
            savedDraftBaseline = draft.framing to draft.filters
            _hasUnsavedDraftChanges.value = false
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

    private suspend fun runSync(albumId: Long, showWhenZero: Boolean) {
        _isSyncing.value = true
        try {
            val result = repository.syncAlbum(albumId)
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
        private const val MAX_UNDO_STEPS = 30
        private const val CONTINUOUS_UNDO_DEBOUNCE_MS = 450L
        private const val PAUSE_TOGGLE_DEBOUNCE_MS = 300L
        private const val ACTION_FEEDBACK_DURATION_MS = 2_200L
    }
}
