// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers.data.repository

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.room.withTransaction
import io.github.ultimatewallpapers.BuildConfig
import io.github.ultimatewallpapers.R
import io.github.ultimatewallpapers.data.backup.BackupAlbum
import io.github.ultimatewallpapers.data.backup.BackupAlbumSource
import io.github.ultimatewallpapers.data.backup.BackupDocument
import io.github.ultimatewallpapers.data.backup.BackupImportMode
import io.github.ultimatewallpapers.data.backup.BackupImportResult
import io.github.ultimatewallpapers.data.backup.BackupKind
import io.github.ultimatewallpapers.data.backup.BackupMediaMatcher
import io.github.ultimatewallpapers.data.backup.BackupMediaOverride
import io.github.ultimatewallpapers.data.backup.BackupSerializer
import io.github.ultimatewallpapers.data.backup.BackupSettings
import io.github.ultimatewallpapers.data.db.AlbumEntity
import io.github.ultimatewallpapers.data.db.AlbumSourceEntity
import io.github.ultimatewallpapers.data.db.AlbumSummary
import io.github.ultimatewallpapers.data.db.AppDatabase
import io.github.ultimatewallpapers.data.db.MediaItemEntity
import io.github.ultimatewallpapers.data.db.PendingMediaOverrideEntity
import io.github.ultimatewallpapers.data.db.PlaybackStateEntity
import io.github.ultimatewallpapers.data.db.ShuffleEntryEntity
import io.github.ultimatewallpapers.data.model.AppSettings
import io.github.ultimatewallpapers.data.model.ConfigOrigin
import io.github.ultimatewallpapers.data.model.EffectiveVisualConfig
import io.github.ultimatewallpapers.data.model.FilterConfig
import io.github.ultimatewallpapers.data.model.FramingConfig
import io.github.ultimatewallpapers.data.model.MediaType
import io.github.ultimatewallpapers.data.model.SourceType
import io.github.ultimatewallpapers.data.model.SyncResult
import io.github.ultimatewallpapers.data.prefs.SettingsRepository
import io.github.ultimatewallpapers.data.saf.SafFolderScanner
import io.github.ultimatewallpapers.wallpaper.WallpaperCommand
import io.github.ultimatewallpapers.wallpaper.WallpaperCommandBus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

data class QueueWindowItem(
    val position: Int,
    val media: MediaItemEntity,
)

data class QueueSnapshot(
    val albumId: Long,
    val currentPosition: Int,
    val totalCount: Int,
    val previousItems: List<QueueWindowItem>,
    val currentItem: QueueWindowItem?,
    val upcomingItems: List<QueueWindowItem>,
)

data class MediaOverrideBackup(
    val documentUri: String,
    val framingOverrideJson: String?,
    val filterOverrideJson: String?,
)

sealed interface DeletedBackup {
    val urisToReleaseOnCommit: List<String>

    data class DeletedSource(
        val source: AlbumSourceEntity,
        val mediaOverrides: List<MediaOverrideBackup>,
    ) : DeletedBackup {
        override val urisToReleaseOnCommit: List<String> = listOf(source.uri)
    }

    data class DeletedAlbum(
        val album: AlbumEntity,
        val sources: List<AlbumSourceEntity>,
        val mediaOverrides: List<MediaOverrideBackup>,
    ) : DeletedBackup {
        override val urisToReleaseOnCommit: List<String> = sources.map { it.uri }
    }
}

class WallpaperRepository(
    context: Context,
    private val db: AppDatabase,
    val settingsRepository: SettingsRepository,
    val commandBus: WallpaperCommandBus,
) {
    private val appContext = context.applicationContext
    private val scanner = SafFolderScanner(appContext)
    private val syncMutex = Mutex()
    private val playbackMutex = Mutex()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val albumDao = db.albumDao()
    private val sourceDao = db.albumSourceDao()
    private val mediaDao = db.mediaItemDao()
    private val shuffleDao = db.shuffleDao()
    private val playbackStateDao = db.playbackStateDao()
    private val pendingOverrideDao = db.pendingMediaOverrideDao()

    val settingsFlow: Flow<AppSettings> = settingsRepository.settingsFlow
    val albumSummariesFlow: Flow<List<AlbumSummary>> = albumDao.observeAlbumSummaries()
    val activeAlbumFlow: Flow<AlbumEntity?> = albumDao.observeActiveAlbum()

    fun observeSources(albumId: Long): Flow<List<AlbumSourceEntity>> =
        sourceDao.observeSources(albumId)

    fun observeMediaForAlbum(albumId: Long): Flow<List<MediaItemEntity>> =
        mediaDao.observeAllForAlbum(albumId)

    fun observePendingOverrideCount(albumId: Long): Flow<Int> =
        pendingOverrideDao.observeCountForAlbum(albumId)

    fun getPersistedReadUriSet(): Set<String> =
        runCatching {
            appContext.contentResolver.persistedUriPermissions
                .asSequence()
                .filter { it.isReadPermission }
                .map { it.uri.toString() }
                .toSet()
        }.getOrDefault(emptySet())

    suspend fun getMediaById(mediaId: Long): MediaItemEntity? = withContext(Dispatchers.IO) {
        mediaDao.getById(mediaId)
    }

    suspend fun saveMediaVisualOverride(
        mediaId: Long,
        framing: FramingConfig,
        filters: FilterConfig,
    ) = withContext(Dispatchers.IO) {
        mediaDao.updateFramingOverride(mediaId, json.encodeToString(framing))
        mediaDao.updateFilterOverride(mediaId, json.encodeToString(filters))
        commandBus.send(WallpaperCommand.RefreshCurrentVisuals)
    }

    suspend fun clearMediaVisualOverride(mediaId: Long) = withContext(Dispatchers.IO) {
        mediaDao.updateFramingOverride(mediaId, null)
        mediaDao.updateFilterOverride(mediaId, null)
        commandBus.send(WallpaperCommand.RefreshCurrentVisuals)
    }

    suspend fun applyVisualConfigToAlbum(
        albumId: Long,
        framing: FramingConfig,
        filters: FilterConfig,
        clearPerMediaOverrides: Boolean,
    ) = withContext(Dispatchers.IO) {
        // Never leak per-video timestamps onto an entire album
        val albumFraming = framing.copy(videoStartMs = 0L, videoEndMs = null)
        db.withTransaction {
            albumDao.updateFramingOverride(albumId, json.encodeToString(albumFraming))
            albumDao.updateFilterOverride(albumId, json.encodeToString(filters))
            if (clearPerMediaOverrides) {
                mediaDao.clearFramingOverridesForAlbum(albumId)
                mediaDao.clearFilterOverridesForAlbum(albumId)
            }
        }
        commandBus.send(WallpaperCommand.RefreshCurrentVisuals)
    }

    suspend fun saveGlobalVisualConfig(
        framing: FramingConfig,
        filters: FilterConfig,
    ) = withContext(Dispatchers.IO) {
        // Never leak per-video timestamps onto global defaults
        val globalFraming = framing.copy(videoStartMs = 0L, videoEndMs = null)
        settingsRepository.updateGlobalFraming(globalFraming)
        settingsRepository.updateGlobalFilters(filters)
        commandBus.send(WallpaperCommand.RefreshCurrentVisuals)
    }

    /**
     * Inserts/moves [media] into the active album's shuffle queue right after the currently playing
     * wallpaper (and right before the scheduled next one) without duplicates, then displays it immediately.
     */
    suspend fun startFromMediaNow(media: MediaItemEntity): Int = withContext(Dispatchers.IO) {
        val targetPos = playbackMutex.withLock {
            val activeAlbum = albumDao.getActiveAlbum()
            if (activeAlbum?.id != media.albumId) {
                albumDao.setActiveAlbum(media.albumId)
            }

            val queue = ensureQueueReadyLocked(media.albumId, recentIds = emptyList())
            val state = playbackStateDao.getState()
            val currentPos = resolveCursorLocked(media.albumId, queue, state)
            val ids = queue.map { it.mediaId }

            val (newOrder, newCursorPos) = ShuffleQueuePlanner.placeImmediatelyAfterCurrent(
                currentQueue = ids,
                currentPos = currentPos,
                targetMediaId = media.id,
            )

            val entries = newOrder.mapIndexed { idx, id ->
                ShuffleEntryEntity(
                    albumId = media.albumId,
                    position = idx,
                    mediaId = id,
                    played = idx <= newCursorPos,
                )
            }
            shuffleDao.replaceQueue(media.albumId, entries)
            playbackStateDao.saveState(
                PlaybackStateEntity(
                    activeAlbumId = media.albumId,
                    currentMediaId = media.id,
                    currentVideoPositionMs = 0L,
                    accumulatedUnlockedMs = 0L,
                    currentQueuePosition = newCursorPos,
                )
            )
            newCursorPos
        }

        commandBus.send(WallpaperCommand.JumpToQueuePosition(targetPos))
        targetPos
    }

    suspend fun ensureDefaultAlbum(): AlbumEntity = withContext(Dispatchers.IO) {
        val existing = albumDao.getActiveAlbum()
        if (existing != null) return@withContext existing

        val count = albumDao.countAlbums()
        if (count == 0) {
            val id = albumDao.insertAlbum(
                AlbumEntity(name = appContext.getString(R.string.album_default_name), isActive = true)
            )
            albumDao.getAlbumById(id)!!
        } else {
            val summaries = albumDao.observeAlbumSummaries().first()
            val firstId = summaries.first().id
            albumDao.setActiveAlbum(firstId)
            albumDao.getAlbumById(firstId)!!
        }
    }

    suspend fun createAlbum(name: String, activate: Boolean = false): Long = withContext(Dispatchers.IO) {
        val trimmed = name.trim().ifBlank { appContext.getString(R.string.album_new_default_name) }
        val id = albumDao.insertAlbum(AlbumEntity(name = trimmed, isActive = false))
        if (activate) {
            setActiveAlbum(id)
        }
        id
    }

    suspend fun renameAlbum(albumId: Long, newName: String) = withContext(Dispatchers.IO) {
        val trimmed = newName.trim()
        if (trimmed.isNotEmpty()) {
            albumDao.renameAlbum(albumId, trimmed)
        }
    }

    /**
     * Deletes an album and returns a [DeletedBackup.DeletedAlbum] for Undo.
     * Call [commitDeletionCleanup] after the Undo Snackbar expires to release unreferenced SAF permissions.
     */
    suspend fun deleteAlbumWithBackup(albumId: Long): Pair<AlbumEntity, DeletedBackup.DeletedAlbum?> =
        withContext(Dispatchers.IO) {
            val album = albumDao.getAlbumById(albumId)
            val sources = sourceDao.getSources(albumId)
            val overrides = mediaDao.getAllForAlbum(albumId)
                .filter { it.framingOverrideJson != null || it.filterOverrideJson != null }
                .map { MediaOverrideBackup(it.documentUri, it.framingOverrideJson, it.filterOverrideJson) }
            val backup = album?.let { DeletedBackup.DeletedAlbum(it, sources, overrides) }

            val wasActive = album?.isActive == true
            albumDao.deleteAlbum(albumId)

            val active = ensureDefaultAlbum()
            if (wasActive) {
                playbackStateDao.saveState(
                    PlaybackStateEntity(
                        activeAlbumId = active.id,
                        currentMediaId = null,
                        currentVideoPositionMs = 0L,
                        accumulatedUnlockedMs = 0L,
                        currentQueuePosition = 0,
                    )
                )
                commandBus.send(WallpaperCommand.ReloadActiveAlbum)
            }
            active to backup
        }

    suspend fun restoreDeletedBackup(backup: DeletedBackup): Long = withContext(Dispatchers.IO) {
        when (backup) {
            is DeletedBackup.DeletedSource -> {
                val src = backup.source
                val albumExists = albumDao.getAlbumById(src.albumId) != null
                val targetAlbumId = if (albumExists) src.albumId else ensureDefaultAlbum().id
                if (sourceDao.findByUri(targetAlbumId, src.uri) == null) {
                    sourceDao.insertSource(
                        AlbumSourceEntity(
                            albumId = targetAlbumId,
                            uri = src.uri,
                            sourceType = src.sourceType,
                            includeSubfolders = src.includeSubfolders,
                            displayName = src.displayName,
                        )
                    )
                }
                syncAlbum(targetAlbumId)
                restoreMediaOverrides(targetAlbumId, backup.mediaOverrides)
                commandBus.send(WallpaperCommand.ReloadActiveAlbum)
                targetAlbumId
            }

            is DeletedBackup.DeletedAlbum -> {
                val restoredId = albumDao.insertAlbum(
                    AlbumEntity(
                        name = backup.album.name,
                        isActive = false,
                        framingOverrideJson = backup.album.framingOverrideJson,
                        filterOverrideJson = backup.album.filterOverrideJson,
                        lastSyncedAt = 0L,
                    )
                )
                for (src in backup.sources) {
                    sourceDao.insertSource(
                        AlbumSourceEntity(
                            albumId = restoredId,
                            uri = src.uri,
                            sourceType = src.sourceType,
                            includeSubfolders = src.includeSubfolders,
                            displayName = src.displayName,
                        )
                    )
                }
                if (backup.album.isActive) {
                    setActiveAlbum(restoredId)
                }
                syncAlbum(restoredId)
                restoreMediaOverrides(restoredId, backup.mediaOverrides)
                commandBus.send(WallpaperCommand.ReloadActiveAlbum)
                restoredId
            }
        }
    }

    suspend fun commitDeletionCleanup(backup: DeletedBackup) = withContext(Dispatchers.IO) {
        for (uri in backup.urisToReleaseOnCommit) {
            if (sourceDao.countReferencesToUri(uri) == 0) {
                runCatching {
                    appContext.contentResolver.releasePersistableUriPermission(
                        Uri.parse(uri),
                        Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                }
            }
        }
    }

    private suspend fun restoreMediaOverrides(albumId: Long, overrides: List<MediaOverrideBackup>) {
        if (overrides.isEmpty()) return
        val byUri = mediaDao.getAllForAlbum(albumId).associateBy { it.documentUri }
        for (ov in overrides) {
            val media = byUri[ov.documentUri] ?: continue
            if (ov.framingOverrideJson != null) {
                mediaDao.updateFramingOverride(media.id, ov.framingOverrideJson)
            }
            if (ov.filterOverrideJson != null) {
                mediaDao.updateFilterOverride(media.id, ov.filterOverrideJson)
            }
        }
    }

    suspend fun setActiveAlbum(albumId: Long) = withContext(Dispatchers.IO) {
        albumDao.setActiveAlbum(albumId)
        val currentState = playbackStateDao.getState() ?: PlaybackStateEntity()
        if (currentState.activeAlbumId != albumId) {
            playbackStateDao.saveState(
                currentState.copy(
                    activeAlbumId = albumId,
                    currentMediaId = null,
                    currentVideoPositionMs = 0L,
                    accumulatedUnlockedMs = 0L,
                    currentQueuePosition = 0,
                )
            )
            commandBus.send(WallpaperCommand.ReloadActiveAlbum)
        }
    }

    suspend fun addFolderSource(
        albumId: Long,
        treeUri: Uri,
        includeSubfolders: Boolean = true,
    ): SyncResult = withContext(Dispatchers.IO) {
        runCatching {
            appContext.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
        val uriString = treeUri.toString()
        val existing = sourceDao.findByUri(albumId, uriString)
        if (existing == null) {
            val displayName = scanner.resolveDisplayName(treeUri, SourceType.FOLDER)
            sourceDao.insertSource(
                AlbumSourceEntity(
                    albumId = albumId,
                    uri = uriString,
                    sourceType = SourceType.FOLDER,
                    includeSubfolders = includeSubfolders,
                    displayName = displayName,
                )
            )
        }
        syncAlbum(albumId)
    }

    suspend fun addFileSources(
        albumId: Long,
        fileUris: List<Uri>,
    ): SyncResult = withContext(Dispatchers.IO) {
        for (fileUri in fileUris) {
            runCatching {
                appContext.contentResolver.takePersistableUriPermission(
                    fileUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            val uriString = fileUri.toString()
            if (sourceDao.findByUri(albumId, uriString) == null) {
                val displayName = scanner.resolveDisplayName(fileUri, SourceType.FILE)
                sourceDao.insertSource(
                    AlbumSourceEntity(
                        albumId = albumId,
                        uri = uriString,
                        sourceType = SourceType.FILE,
                        includeSubfolders = false,
                        displayName = displayName,
                    )
                )
            }
        }
        syncAlbum(albumId)
    }

    suspend fun setSourceIncludeSubfolders(source: AlbumSourceEntity, includeSubfolders: Boolean): SyncResult =
        withContext(Dispatchers.IO) {
            sourceDao.setIncludeSubfolders(source.id, includeSubfolders)
            syncAlbum(source.albumId)
        }

    /**
     * Re-binds an imported or revoked SAF source to a freshly authorized URI, immediately
     * resyncing the album and auto-applying any pending per-media customizations.
     */
    suspend fun reauthorizeSource(source: AlbumSourceEntity, newUri: Uri): SyncResult =
        withContext(Dispatchers.IO) {
            runCatching {
                appContext.contentResolver.takePersistableUriPermission(
                    newUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            val newUriString = newUri.toString()
            val newDisplayName = scanner.resolveDisplayName(newUri, source.sourceType)
            val existingSame = sourceDao.findByUri(source.albumId, newUriString)
            if (existingSame != null && existingSame.id != source.id) {
                sourceDao.deleteSource(source.id)
            } else {
                sourceDao.updateSourceUri(source.id, newUriString, newDisplayName)
            }
            val result = syncAlbum(source.albumId)
            val activeAlbum = albumDao.getActiveAlbum()
            if (activeAlbum?.id == source.albumId) {
                commandBus.send(WallpaperCommand.ReloadActiveAlbum)
                commandBus.send(WallpaperCommand.RefreshCurrentVisuals)
            }
            result
        }

    // --- Backup Export & Import (100% offline SAF JSON) ---

    suspend fun buildFullBackupDocument(): BackupDocument = withContext(Dispatchers.IO) {
        val currentSettings = settingsFlow.first()
        val allAlbums = albumDao.getAllAlbums().map { buildBackupAlbum(it) }
        BackupDocument(
            format = BackupDocument.BACKUP_FORMAT_ID,
            schemaVersion = BackupDocument.CURRENT_SCHEMA_VERSION,
            appVersion = BuildConfig.VERSION_NAME,
            exportedAtEpochMs = System.currentTimeMillis(),
            kind = BackupKind.FULL,
            settings = BackupSettings.fromAppSettings(currentSettings),
            albums = allAlbums,
        )
    }

    suspend fun buildSingleAlbumBackupDocument(albumId: Long): BackupDocument? = withContext(Dispatchers.IO) {
        val album = albumDao.getAlbumById(albumId) ?: return@withContext null
        BackupDocument(
            format = BackupDocument.BACKUP_FORMAT_ID,
            schemaVersion = BackupDocument.CURRENT_SCHEMA_VERSION,
            appVersion = BuildConfig.VERSION_NAME,
            exportedAtEpochMs = System.currentTimeMillis(),
            kind = BackupKind.ALBUM,
            settings = null,
            albums = listOf(buildBackupAlbum(album)),
        )
    }

    private suspend fun buildBackupAlbum(album: AlbumEntity): BackupAlbum {
        val sources = sourceDao.getSources(album.id).map { src ->
            BackupAlbumSource(
                uri = src.uri,
                sourceType = src.sourceType,
                includeSubfolders = src.includeSubfolders,
                displayName = src.displayName,
            )
        }
        val overridesByUri = LinkedHashMap<String, BackupMediaOverride>()
        // Include pending un-restored overrides first so nothing is lost on re-export
        for (pending in pendingOverrideDao.getAllForAlbum(album.id)) {
            val framing = pending.framingOverrideJson?.let {
                runCatching { json.decodeFromString<FramingConfig>(it) }.getOrNull()
            }
            val filters = pending.filterOverrideJson?.let {
                runCatching { json.decodeFromString<FilterConfig>(it) }.getOrNull()
            }
            if (framing != null || filters != null) {
                overridesByUri[pending.documentUri] = BackupMediaOverride(
                    documentUri = pending.documentUri,
                    displayName = pending.displayName,
                    mediaType = pending.mediaType,
                    sizeBytes = pending.sizeBytes,
                    relativePathHint = pending.relativePathHint
                        ?: BackupMediaMatcher.extractRelativePathHint(pending.documentUri),
                    framingOverride = framing,
                    filterOverride = filters,
                )
            }
        }
        // Live media overrides take priority over any older pending entry
        for (media in mediaDao.getAllForAlbum(album.id)) {
            if (media.framingOverrideJson == null && media.filterOverrideJson == null) continue
            val framing = media.framingOverrideJson?.let {
                runCatching { json.decodeFromString<FramingConfig>(it) }.getOrNull()
            }
            val filters = media.filterOverrideJson?.let {
                runCatching { json.decodeFromString<FilterConfig>(it) }.getOrNull()
            }
            if (framing != null || filters != null) {
                overridesByUri[media.documentUri] = BackupMediaOverride(
                    documentUri = media.documentUri,
                    displayName = media.displayName,
                    mediaType = media.mediaType,
                    sizeBytes = media.sizeBytes,
                    relativePathHint = BackupMediaMatcher.extractRelativePathHint(media.documentUri),
                    framingOverride = framing,
                    filterOverride = filters,
                )
            }
        }

        return BackupAlbum(
            name = album.name,
            isActive = album.isActive,
            framingOverride = album.framingOverrideJson?.let {
                runCatching { json.decodeFromString<FramingConfig>(it) }.getOrNull()
            },
            filterOverride = album.filterOverrideJson?.let {
                runCatching { json.decodeFromString<FilterConfig>(it) }.getOrNull()
            },
            sources = sources,
            mediaOverrides = overridesByUri.values.toList(),
        )
    }

    suspend fun writeBackupToUri(uri: Uri, document: BackupDocument): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = BackupSerializer.encode(document).toByteArray(Charsets.UTF_8)
            val stream = runCatching { appContext.contentResolver.openOutputStream(uri, "wt") }.getOrNull()
                ?: appContext.contentResolver.openOutputStream(uri)
                ?: error(appContext.getString(R.string.error_backup_write_open))
            stream.use { out ->
                out.write(payload)
                out.flush()
            }
            payload.size
        }
    }

    suspend fun readBackupFromUri(uri: Uri): Result<BackupDocument> = withContext(Dispatchers.IO) {
        runCatching {
            val maxBytes = 16 * 1024 * 1024 // 16 MB safety guard
            val raw = appContext.contentResolver.openInputStream(uri)?.use { input ->
                val bytes = input.readBytes()
                if (bytes.size > maxBytes) {
                    error(appContext.getString(R.string.error_backup_file_too_large))
                }
                bytes.toString(Charsets.UTF_8)
            } ?: error(appContext.getString(R.string.error_backup_read_open))
            BackupSerializer.decode(raw).getOrThrow()
        }
    }

    suspend fun importBackup(
        document: BackupDocument,
        importSettings: Boolean,
        importAlbums: Boolean,
        mode: BackupImportMode,
    ): BackupImportResult = withContext(Dispatchers.IO) {
        var restoredSettings = false
        if (importSettings && document.settings != null) {
            settingsRepository.replaceAllSettings(document.settings.toAppSettings())
            restoredSettings = true
        }

        var importedAlbumCount = 0
        var totalAppliedNow = 0
        var totalPendingRemaining = 0
        var sourcesNeedingReauth = 0
        var primaryAlbumId: Long? = null
        var desiredActiveAlbumId: Long? = null

        if (importAlbums && document.albums.isNotEmpty()) {
            if (mode == BackupImportMode.REPLACE_ALL) {
                // Intentionally keep persisted SAF permissions intact so re-imported folders stay usable immediately
                albumDao.getAllAlbums().forEach { albumDao.deleteAlbum(it.id) }
            }

            val persistedUris = getPersistedReadUriSet()

            for (backupAlbum in document.albums) {
                val framingJson = backupAlbum.framingOverride?.let { json.encodeToString(it) }
                val filterJson = backupAlbum.filterOverride?.let { json.encodeToString(it) }

                val albumId: Long = when (mode) {
                    BackupImportMode.MERGE -> {
                        val existing = albumDao.findByNameIgnoreCase(backupAlbum.name.trim())
                        if (existing != null) {
                            if (framingJson != null) albumDao.updateFramingOverride(existing.id, framingJson)
                            if (filterJson != null) albumDao.updateFilterOverride(existing.id, filterJson)
                            existing.id
                        } else {
                            albumDao.insertAlbum(
                                AlbumEntity(
                                    name = backupAlbum.name.trim().ifBlank { appContext.getString(R.string.album_imported_default_name) },
                                    isActive = false,
                                    framingOverrideJson = framingJson,
                                    filterOverrideJson = filterJson,
                                )
                            )
                        }
                    }

                    BackupImportMode.COPY -> {
                        val uniqueName = buildUniqueCopyName(
                            backupAlbum.name.trim().ifBlank { appContext.getString(R.string.album_default_label) }
                        )
                        albumDao.insertAlbum(
                            AlbumEntity(
                                name = uniqueName,
                                isActive = false,
                                framingOverrideJson = framingJson,
                                filterOverrideJson = filterJson,
                            )
                        )
                    }

                    BackupImportMode.REPLACE_ALL -> {
                        albumDao.insertAlbum(
                            AlbumEntity(
                                name = backupAlbum.name.trim().ifBlank { appContext.getString(R.string.album_imported_default_name) },
                                isActive = false,
                                framingOverrideJson = framingJson,
                                filterOverrideJson = filterJson,
                            )
                        )
                    }
                }

                if (primaryAlbumId == null) primaryAlbumId = albumId
                if (backupAlbum.isActive && desiredActiveAlbumId == null) {
                    desiredActiveAlbumId = albumId
                }

                for (src in backupAlbum.sources) {
                    if (sourceDao.findByUri(albumId, src.uri) == null) {
                        sourceDao.insertSource(
                            AlbumSourceEntity(
                                albumId = albumId,
                                uri = src.uri,
                                sourceType = src.sourceType,
                                includeSubfolders = src.includeSubfolders,
                                displayName = src.displayName.ifBlank { "Source" },
                            )
                        )
                    }
                    if (src.uri !in persistedUris) {
                        sourcesNeedingReauth++
                    }
                }

                val pendingEntries = backupAlbum.mediaOverrides.mapNotNull { ov ->
                    val ovFraming = ov.framingOverride?.let { json.encodeToString(it) }
                    val ovFilters = ov.filterOverride?.let { json.encodeToString(it) }
                    if (ovFraming == null && ovFilters == null) return@mapNotNull null
                    PendingMediaOverrideEntity(
                        albumId = albumId,
                        documentUri = ov.documentUri,
                        displayName = ov.displayName,
                        mediaType = ov.mediaType,
                        sizeBytes = ov.sizeBytes,
                        relativePathHint = ov.relativePathHint
                            ?: BackupMediaMatcher.extractRelativePathHint(ov.documentUri),
                        framingOverrideJson = ovFraming,
                        filterOverrideJson = ovFilters,
                    )
                }

                val pendingBefore = pendingEntries.size
                if (pendingEntries.isNotEmpty()) {
                    pendingEntries.chunked(500).forEach { pendingOverrideDao.insertAll(it) }
                }

                syncAlbum(albumId)

                val remainingForAlbum = pendingOverrideDao.getAllForAlbum(albumId).size
                totalAppliedNow += (pendingBefore - remainingForAlbum).coerceAtLeast(0)
                totalPendingRemaining += remainingForAlbum
                importedAlbumCount++
            }

            if (mode == BackupImportMode.REPLACE_ALL && desiredActiveAlbumId != null) {
                setActiveAlbum(desiredActiveAlbumId)
            } else {
                ensureDefaultAlbum()
            }
            commandBus.send(WallpaperCommand.ReloadActiveAlbum)
        }

        if (restoredSettings || importedAlbumCount > 0) {
            commandBus.send(WallpaperCommand.RefreshCurrentVisuals)
        }

        BackupImportResult(
            restoredSettings = restoredSettings,
            importedAlbumCount = importedAlbumCount,
            appliedOverridesNow = totalAppliedNow,
            pendingOverridesCount = totalPendingRemaining,
            sourcesNeedingReauth = sourcesNeedingReauth,
            primaryAlbumId = primaryAlbumId,
        )
    }

    private suspend fun buildUniqueCopyName(baseName: String): String {
        val candidate1 = "$baseName (import)"
        if (albumDao.findByNameIgnoreCase(candidate1) == null) return candidate1
        var index = 2
        while (index < 100) {
            val candidate = "$baseName (import $index)"
            if (albumDao.findByNameIgnoreCase(candidate) == null) return candidate
            index++
        }
        return "$baseName (${System.currentTimeMillis() % 10000})"
    }

    /**
     * Deletes a file/folder source and returns a backup for 5-second Undo restoration.
     * SAF permission release is deferred until [commitDeletionCleanup] is called.
     */
    suspend fun removeSourceWithBackup(source: AlbumSourceEntity): Pair<SyncResult, DeletedBackup.DeletedSource> =
        withContext(Dispatchers.IO) {
            val overrides = mediaDao.getAllForSource(source.id)
                .filter { it.framingOverrideJson != null || it.filterOverrideJson != null }
                .map { MediaOverrideBackup(it.documentUri, it.framingOverrideJson, it.filterOverrideJson) }
            val backup = DeletedBackup.DeletedSource(source = source, mediaOverrides = overrides)

            sourceDao.deleteSource(source.id)
            val result = syncAlbum(source.albumId)
            val activeAlbum = albumDao.getActiveAlbum()
            if (activeAlbum?.id == source.albumId) {
                commandBus.send(WallpaperCommand.ReloadActiveAlbum)
            }
            result to backup
        }

    suspend fun syncAlbum(albumId: Long): SyncResult = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            val sources = sourceDao.getSources(albumId)
            val scannedByUri = LinkedHashMap<String, io.github.ultimatewallpapers.data.saf.ScannedMedia>(1024)
            for (source in sources) {
                val items = scanner.scanSource(source)
                for (item in items) {
                    if (!scannedByUri.containsKey(item.documentUri)) {
                        scannedByUri[item.documentUri] = item
                    }
                }
            }

            val existingItems = mediaDao.getAllForAlbum(albumId)
            val existingByUri = existingItems.associateBy { it.documentUri }

            val toInsert = ArrayList<MediaItemEntity>()
            val toUpdate = ArrayList<MediaItemEntity>()
            val toDeleteIds = ArrayList<Long>()

            var addedPhotos = 0
            var addedVideos = 0

            for ((uri, scanned) in scannedByUri) {
                val old = existingByUri[uri]
                if (old == null) {
                    toInsert.add(
                        MediaItemEntity(
                            albumId = albumId,
                            sourceId = scanned.sourceId,
                            documentUri = scanned.documentUri,
                            displayName = scanned.displayName,
                            mediaType = scanned.mediaType,
                            mimeType = scanned.mimeType,
                            sizeBytes = scanned.sizeBytes,
                            lastModified = scanned.lastModified,
                        )
                    )
                    when (scanned.mediaType) {
                        MediaType.PHOTO -> addedPhotos++
                        MediaType.VIDEO -> addedVideos++
                    }
                } else if (
                    old.sourceId != scanned.sourceId ||
                    old.displayName != scanned.displayName ||
                    old.lastModified != scanned.lastModified ||
                    old.sizeBytes != scanned.sizeBytes ||
                    old.mimeType != scanned.mimeType
                ) {
                    toUpdate.add(
                        old.copy(
                            sourceId = scanned.sourceId,
                            displayName = scanned.displayName,
                            mimeType = scanned.mimeType,
                            sizeBytes = scanned.sizeBytes,
                            lastModified = scanned.lastModified,
                        )
                    )
                }
            }

            for (old in existingItems) {
                if (!scannedByUri.containsKey(old.documentUri)) {
                    toDeleteIds.add(old.id)
                }
            }

            val insertedIds = ArrayList<Long>(toInsert.size)
            var appliedPendingOverrides = 0
            db.withTransaction {
                if (toDeleteIds.isNotEmpty()) {
                    toDeleteIds.chunked(500).forEach { mediaDao.deleteByIds(it) }
                }
                if (toInsert.isNotEmpty()) {
                    toInsert.chunked(500).forEach { chunk ->
                        insertedIds.addAll(mediaDao.insertAll(chunk).filter { it > 0L })
                    }
                }
                if (toUpdate.isNotEmpty()) {
                    toUpdate.chunked(500).forEach { mediaDao.updateAll(it) }
                }

                appliedPendingOverrides = applyPendingOverridesLocked(albumId)
                reconcileQueueAfterSyncLocked(albumId, insertedIds)
                albumDao.updateLastSyncedAt(albumId, System.currentTimeMillis())
            }

            val finalTotal = mediaDao.countForAlbum(albumId)
            val activeAlbum = albumDao.getActiveAlbum()
            if (activeAlbum?.id == albumId) {
                if (addedPhotos + addedVideos > 0 || toDeleteIds.isNotEmpty()) {
                    val state = playbackStateDao.getState()
                    if (state?.currentMediaId == null || state.currentMediaId in toDeleteIds) {
                        commandBus.send(WallpaperCommand.ReloadActiveAlbum)
                    }
                }
                if (appliedPendingOverrides > 0) {
                    commandBus.send(WallpaperCommand.RefreshCurrentVisuals)
                }
            }

            SyncResult(
                albumId = albumId,
                addedPhotos = addedPhotos,
                addedVideos = addedVideos,
                removedCount = toDeleteIds.size,
                totalCount = finalTotal,
            )
        }
    }

    private suspend fun applyPendingOverridesLocked(albumId: Long): Int {
        val pending = pendingOverrideDao.getAllForAlbum(albumId)
        if (pending.isEmpty()) return 0
        val mediaList = mediaDao.getAllForAlbum(albumId)
        if (mediaList.isEmpty()) return 0

        val candidates = mediaList.map {
            BackupMediaMatcher.MediaCandidate(
                id = it.id,
                documentUri = it.documentUri,
                displayName = it.displayName,
                mediaType = it.mediaType,
                sizeBytes = it.sizeBytes,
            )
        }
        val rules = pending.map {
            BackupMediaMatcher.PendingRule(
                pendingId = it.id,
                documentUri = it.documentUri,
                displayName = it.displayName,
                mediaType = it.mediaType,
                sizeBytes = it.sizeBytes,
                relativePathHint = it.relativePathHint,
            )
        }
        val matches = BackupMediaMatcher.matchOverrides(candidates, rules)
        if (matches.isEmpty()) return 0

        val pendingById = pending.associateBy { it.id }
        val consumedIds = ArrayList<Long>(matches.size)
        for ((mediaId, pendingId) in matches) {
            val rule = pendingById[pendingId] ?: continue
            if (rule.framingOverrideJson != null) {
                mediaDao.updateFramingOverride(mediaId, rule.framingOverrideJson)
            }
            if (rule.filterOverrideJson != null) {
                mediaDao.updateFilterOverride(mediaId, rule.filterOverrideJson)
            }
            consumedIds.add(pendingId)
        }
        if (consumedIds.isNotEmpty()) {
            consumedIds.chunked(500).forEach { pendingOverrideDao.deleteByIds(it) }
        }
        return consumedIds.size
    }

    /**
     * Keeps the single-cursor shuffle queue densely indexed (0..N-1) with every media appearing
     * exactly once, mixing newly added media into the upcoming unplayed tail.
     */
    private suspend fun reconcileQueueAfterSyncLocked(albumId: Long, insertedIds: List<Long>) {
        val allValidIds = mediaDao.getAllIdsForAlbum(albumId).toHashSet()
        if (allValidIds.isEmpty()) {
            shuffleDao.clearForAlbum(albumId)
            return
        }

        val state = playbackStateDao.getState()
        val existingQueue = shuffleDao.getAllForAlbum(albumId)
            .filter { it.mediaId in allValidIds }

        if (existingQueue.isEmpty()) {
            val freshOrder = ShuffleQueuePlanner.buildNonRepeatingCycle(allValidIds.toList())
            val entries = freshOrder.mapIndexed { idx, mediaId ->
                ShuffleEntryEntity(albumId = albumId, position = idx, mediaId = mediaId, played = false)
            }
            shuffleDao.replaceQueue(albumId, entries)
            return
        }

        val seenInQueue = existingQueue.map { it.mediaId }.toHashSet()
        val missingIds = allValidIds.filter { it !in seenInQueue }
        val toMixIn = (insertedIds.filter { it in allValidIds && it !in seenInQueue } + missingIds).distinct()

        // Find current cursor index cleanly
        val currentIdx = if (state?.activeAlbumId == albumId && state.currentMediaId != null) {
            existingQueue.indexOfFirst { it.mediaId == state.currentMediaId }.takeIf { it >= 0 }
                ?: state.currentQueuePosition.coerceIn(0, existingQueue.lastIndex)
        } else {
            existingQueue.indexOfLast { it.played }.coerceAtLeast(-1)
        }

        val playedPart = if (currentIdx >= 0) existingQueue.subList(0, currentIdx + 1) else emptyList()
        val unplayedPart = if (currentIdx + 1 < existingQueue.size) {
            existingQueue.subList(currentIdx + 1, existingQueue.size).map { it.mediaId }
        } else {
            emptyList()
        }

        val mixedTail = (unplayedPart + toMixIn).shuffled()
        val rebuilt = ArrayList<ShuffleEntryEntity>(playedPart.size + mixedTail.size)
        playedPart.forEachIndexed { idx, entry ->
            rebuilt.add(
                ShuffleEntryEntity(
                    albumId = albumId,
                    position = idx,
                    mediaId = entry.mediaId,
                    played = true,
                )
            )
        }
        mixedTail.forEachIndexed { offset, mediaId ->
            rebuilt.add(
                ShuffleEntryEntity(
                    albumId = albumId,
                    position = playedPart.size + offset,
                    mediaId = mediaId,
                    played = false,
                )
            )
        }

        shuffleDao.replaceQueue(albumId, rebuilt)

        if (state != null && state.activeAlbumId == albumId && rebuilt.isNotEmpty()) {
            val newPos = currentIdx.coerceIn(0, rebuilt.lastIndex)
            playbackStateDao.saveState(
                state.copy(
                    currentQueuePosition = newPos,
                    currentMediaId = rebuilt[newPos].mediaId,
                )
            )
        }
    }

    /**
     * Refreshes the random order of upcoming unplayed media on app restart while strictly
     * preserving the 1-pass-per-media cycle (already shown items are never repeated early).
     */
    suspend fun reshuffleUpcomingActiveAlbum(forceFullCycle: Boolean = false) = withContext(Dispatchers.IO) {
        playbackMutex.withLock {
            val activeAlbum = albumDao.getActiveAlbum() ?: return@withLock
            val allIds = mediaDao.getAllIdsForAlbum(activeAlbum.id)
            if (allIds.size <= 1) return@withLock

            val state = playbackStateDao.getState()
            val currentMediaId = if (state?.activeAlbumId == activeAlbum.id) state.currentMediaId else null

            if (forceFullCycle) {
                val others = allIds.filter { it != currentMediaId }.shuffled()
                val newOrder = if (currentMediaId != null && currentMediaId in allIds) {
                    listOf(currentMediaId) + others
                } else {
                    others
                }
                val entries = newOrder.mapIndexed { idx, id ->
                    ShuffleEntryEntity(
                        albumId = activeAlbum.id,
                        position = idx,
                        mediaId = id,
                        played = idx == 0,
                    )
                }
                shuffleDao.replaceQueue(activeAlbum.id, entries)
                if (state != null && state.activeAlbumId == activeAlbum.id) {
                    playbackStateDao.saveState(
                        state.copy(
                            currentQueuePosition = 0,
                            currentMediaId = entries.firstOrNull()?.mediaId,
                        )
                    )
                }
                return@withLock
            }

            val existing = shuffleDao.getAllForAlbum(activeAlbum.id)
            if (existing.size < 2) return@withLock

            val pos = resolveCursorLocked(activeAlbum.id, existing, state)
            val ids = existing.map { it.mediaId }
            val updatedIds = ShuffleQueuePlanner.reshuffleUpcomingTail(ids, pos)
            val entries = updatedIds.mapIndexed { idx, id ->
                ShuffleEntryEntity(
                    albumId = activeAlbum.id,
                    position = idx,
                    mediaId = id,
                    played = idx <= pos,
                )
            }
            shuffleDao.replaceQueue(activeAlbum.id, entries)
        }
    }

    suspend fun getQueueSnapshot(
        previousLimit: Int = 15,
        upcomingLimit: Int = 40,
    ): QueueSnapshot? = withContext(Dispatchers.IO) {
        playbackMutex.withLock {
            val activeAlbum = albumDao.getActiveAlbum() ?: return@withLock null
            var queue = shuffleDao.getAllForAlbum(activeAlbum.id)
            if (queue.isEmpty()) {
                val allIds = mediaDao.getAllIdsForAlbum(activeAlbum.id)
                if (allIds.isEmpty()) return@withLock QueueSnapshot(activeAlbum.id, 0, 0, emptyList(), null, emptyList())
                val fresh = ShuffleQueuePlanner.buildNonRepeatingCycle(allIds)
                val entries = fresh.mapIndexed { idx, id ->
                    ShuffleEntryEntity(activeAlbum.id, idx, id, played = idx == 0)
                }
                shuffleDao.replaceQueue(activeAlbum.id, entries)
                queue = entries
            }

            val state = playbackStateDao.getState()
            val pos = resolveCursorLocked(activeAlbum.id, queue, state)

            val fromPos = (pos - previousLimit).coerceAtLeast(0)
            val toPos = (pos + upcomingLimit).coerceAtMost(queue.lastIndex)
            val windowEntries = queue.subList(fromPos, toPos + 1)
            val mediaIds = windowEntries.map { it.mediaId }
            val mediaMap = mediaIds.chunked(500)
                .flatMap { mediaDao.getByIds(it) }
                .associateBy { it.id }

            val previousItems = ArrayList<QueueWindowItem>()
            var currentItem: QueueWindowItem? = null
            val upcomingItems = ArrayList<QueueWindowItem>()

            for (entry in windowEntries) {
                val media = mediaMap[entry.mediaId] ?: continue
                val item = QueueWindowItem(position = entry.position, media = media)
                when {
                    entry.position < pos -> previousItems.add(item)
                    entry.position == pos -> currentItem = item
                    else -> upcomingItems.add(item)
                }
            }

            QueueSnapshot(
                albumId = activeAlbum.id,
                currentPosition = pos,
                totalCount = queue.size,
                previousItems = previousItems,
                currentItem = currentItem,
                upcomingItems = upcomingItems,
            )
        }
    }

    suspend fun getCurrentOrStartActiveMedia(): MediaItemEntity? = withContext(Dispatchers.IO) {
        playbackMutex.withLock {
            val activeAlbum = albumDao.getActiveAlbum() ?: return@withContext null
            val queue = ensureQueueReadyLocked(activeAlbum.id, recentIds = emptyList())
            if (queue.isEmpty()) return@withContext null

            val state = playbackStateDao.getState()
            val pos = resolveCursorLocked(activeAlbum.id, queue, state)
            val entry = queue[pos]
            val media = mediaDao.getById(entry.mediaId) ?: return@withContext null

            if (state == null || state.activeAlbumId != activeAlbum.id || state.currentMediaId != media.id) {
                shuffleDao.markPlayedUpTo(activeAlbum.id, pos)
                playbackStateDao.saveState(
                    PlaybackStateEntity(
                        activeAlbumId = activeAlbum.id,
                        currentMediaId = media.id,
                        currentVideoPositionMs = 0L,
                        accumulatedUnlockedMs = 0L,
                        currentQueuePosition = pos,
                    )
                )
            }
            media
        }
    }

    /**
     * Advances strictly along the single-cursor queue:
     * - If on B (after triple-tapping back from A), Next returns to A, then C!
     * - When reaching the end of the cycle (every media shown once), builds a fresh non-repeating cycle.
     */
    suspend fun advanceNext(): MediaItemEntity? = withContext(Dispatchers.IO) {
        playbackMutex.withLock {
            val activeAlbum = albumDao.getActiveAlbum() ?: return@withLock null
            var queue = ensureQueueReadyLocked(activeAlbum.id, recentIds = emptyList())
            if (queue.isEmpty()) return@withLock null

            val state = playbackStateDao.getState()
            val currentPos = resolveCursorLocked(activeAlbum.id, queue, state)
            val nextPos = currentPos + 1

            val targetPos: Int
            if (nextPos < queue.size) {
                targetPos = nextPos
            } else {
                // Full cycle completed! Every media has been shown once -> build brand-new non-repeating shuffle
                val recentIds = queue.takeLast(5).reversed().map { it.mediaId }
                val allIds = mediaDao.getAllIdsForAlbum(activeAlbum.id)
                if (allIds.isEmpty()) return@withLock null
                val newOrder = ShuffleQueuePlanner.buildNonRepeatingCycle(allIds, recentMediaIds = recentIds)
                val newEntries = newOrder.mapIndexed { idx, id ->
                    ShuffleEntryEntity(albumId = activeAlbum.id, position = idx, mediaId = id, played = idx == 0)
                }
                shuffleDao.replaceQueue(activeAlbum.id, newEntries)
                queue = newEntries
                targetPos = 0
            }

            val targetEntry = queue[targetPos]
            val media = mediaDao.getById(targetEntry.mediaId) ?: return@withLock null
            shuffleDao.markPlayedUpTo(activeAlbum.id, targetPos)
            playbackStateDao.saveState(
                PlaybackStateEntity(
                    activeAlbumId = activeAlbum.id,
                    currentMediaId = media.id,
                    currentVideoPositionMs = 0L,
                    accumulatedUnlockedMs = 0L,
                    currentQueuePosition = targetPos,
                )
            )
            media
        }
    }

    /**
     * Moves cursor backward by 1 slot along the same queue so a subsequent Next goes right back
     * to the media we came from (A -> Previous -> B -> Next -> A -> Next -> C).
     */
    suspend fun goPrevious(): MediaItemEntity? = withContext(Dispatchers.IO) {
        playbackMutex.withLock {
            val activeAlbum = albumDao.getActiveAlbum() ?: return@withLock null
            val queue = shuffleDao.getAllForAlbum(activeAlbum.id)
            if (queue.isEmpty()) return@withLock null

            val state = playbackStateDao.getState()
            val currentPos = resolveCursorLocked(activeAlbum.id, queue, state)
            if (currentPos <= 0) return@withLock null

            val prevPos = currentPos - 1
            val prevEntry = queue[prevPos]
            val media = mediaDao.getById(prevEntry.mediaId) ?: return@withLock null

            playbackStateDao.saveState(
                PlaybackStateEntity(
                    activeAlbumId = activeAlbum.id,
                    currentMediaId = media.id,
                    currentVideoPositionMs = 0L,
                    accumulatedUnlockedMs = 0L,
                    currentQueuePosition = prevPos,
                )
            )
            media
        }
    }

    suspend fun jumpToQueuePosition(position: Int): MediaItemEntity? = withContext(Dispatchers.IO) {
        playbackMutex.withLock {
            val activeAlbum = albumDao.getActiveAlbum() ?: return@withLock null
            val queue = shuffleDao.getAllForAlbum(activeAlbum.id)
            if (queue.isEmpty()) return@withLock null

            val targetPos = position.coerceIn(0, queue.lastIndex)
            val entry = queue[targetPos]
            val media = mediaDao.getById(entry.mediaId) ?: return@withLock null

            shuffleDao.markPlayedUpTo(activeAlbum.id, targetPos)
            playbackStateDao.saveState(
                PlaybackStateEntity(
                    activeAlbumId = activeAlbum.id,
                    currentMediaId = media.id,
                    currentVideoPositionMs = 0L,
                    accumulatedUnlockedMs = 0L,
                    currentQueuePosition = targetPos,
                )
            )
            media
        }
    }

    private suspend fun ensureQueueReadyLocked(
        albumId: Long,
        recentIds: List<Long>,
    ): List<ShuffleEntryEntity> {
        val existing = shuffleDao.getAllForAlbum(albumId)
        if (existing.isNotEmpty()) return existing

        val allIds = mediaDao.getAllIdsForAlbum(albumId)
        if (allIds.isEmpty()) return emptyList()

        val order = ShuffleQueuePlanner.buildNonRepeatingCycle(allIds, recentMediaIds = recentIds)
        val entries = order.mapIndexed { idx, id ->
            ShuffleEntryEntity(albumId = albumId, position = idx, mediaId = id, played = false)
        }
        shuffleDao.replaceQueue(albumId, entries)
        return entries
    }

    private fun resolveCursorLocked(
        albumId: Long,
        queue: List<ShuffleEntryEntity>,
        state: PlaybackStateEntity?,
    ): Int {
        if (queue.isEmpty()) return 0
        if (state != null && state.activeAlbumId == albumId) {
            val pos = state.currentQueuePosition
            if (pos in queue.indices && (state.currentMediaId == null || queue[pos].mediaId == state.currentMediaId)) {
                return pos
            }
            if (state.currentMediaId != null) {
                val found = queue.indexOfFirst { it.mediaId == state.currentMediaId }
                if (found >= 0) return found
            }
            return pos.coerceIn(0, queue.lastIndex)
        }
        return 0
    }

    suspend fun getPlaybackState(): PlaybackStateEntity = withContext(Dispatchers.IO) {
        playbackStateDao.getState() ?: PlaybackStateEntity()
    }

    suspend fun savePlaybackProgress(
        videoPositionMs: Long,
        accumulatedUnlockedMs: Long,
    ) = withContext(Dispatchers.IO) {
        playbackMutex.withLock {
            val state = playbackStateDao.getState() ?: return@withLock
            playbackStateDao.saveState(
                state.copy(
                    currentVideoPositionMs = videoPositionMs.coerceAtLeast(0L),
                    accumulatedUnlockedMs = accumulatedUnlockedMs.coerceAtLeast(0L),
                )
            )
        }
    }

    suspend fun getCycleProgress(albumId: Long): Pair<Int, Int> = withContext(Dispatchers.IO) {
        val total = shuffleDao.countEntries(albumId)
        if (total == 0) return@withContext 0 to 0
        val state = playbackStateDao.getState()
        val currentIdx = if (state?.activeAlbumId == albumId) {
            (state.currentQueuePosition + 1).coerceIn(1, total)
        } else {
            shuffleDao.countPlayed(albumId).coerceIn(0, total)
        }
        currentIdx to total
    }

    suspend fun resolveVisualConfig(
        media: MediaItemEntity,
        settings: AppSettings,
    ): EffectiveVisualConfig = withContext(Dispatchers.IO) {
        val album = albumDao.getAlbumById(media.albumId)

        val albumFraming = album?.framingOverrideJson?.let {
            runCatching { json.decodeFromString<FramingConfig>(it) }.getOrNull()
        }
        val mediaFraming = media.framingOverrideJson?.let {
            runCatching { json.decodeFromString<FramingConfig>(it) }.getOrNull()
        }
        val albumFilters = album?.filterOverrideJson?.let {
            runCatching { json.decodeFromString<FilterConfig>(it) }.getOrNull()
        }
        val mediaFilters = media.filterOverrideJson?.let {
            runCatching { json.decodeFromString<FilterConfig>(it) }.getOrNull()
        }

        val (resolvedFraming, framingOrigin) = when {
            mediaFraming != null -> mediaFraming to ConfigOrigin.MEDIA
            albumFraming != null -> albumFraming to ConfigOrigin.ALBUM
            else -> settings.globalFraming to ConfigOrigin.GLOBAL
        }
        val (resolvedFilters, filterOrigin) = when {
            mediaFilters != null -> mediaFilters to ConfigOrigin.MEDIA
            albumFilters != null -> albumFilters to ConfigOrigin.ALBUM
            else -> settings.globalFilters to ConfigOrigin.GLOBAL
        }

        EffectiveVisualConfig(
            framing = resolvedFraming,
            filters = resolvedFilters,
            framingOrigin = framingOrigin,
            filterOrigin = filterOrigin,
        )
    }
}
