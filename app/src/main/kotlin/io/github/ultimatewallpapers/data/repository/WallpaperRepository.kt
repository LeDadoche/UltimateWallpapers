// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers.data.repository

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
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
import io.github.ultimatewallpapers.data.model.MAX_FAVORITE_WEIGHT
import io.github.ultimatewallpapers.data.model.MIN_FAVORITE_WEIGHT
import io.github.ultimatewallpapers.data.model.MediaType
import io.github.ultimatewallpapers.data.model.SourceType
import io.github.ultimatewallpapers.data.model.SyncResult
import io.github.ultimatewallpapers.data.model.resolveFavoriteWeight
import io.github.ultimatewallpapers.data.prefs.LockScreenPlaybackCursor
import io.github.ultimatewallpapers.data.prefs.SettingsRepository
import io.github.ultimatewallpapers.data.saf.SafFolderScanner
import io.github.ultimatewallpapers.data.saf.ScannedFolder
import io.github.ultimatewallpapers.wallpaper.WallpaperCommand
import io.github.ultimatewallpapers.wallpaper.WallpaperCommandBus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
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
    val isFavorite: Boolean = false,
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

    private val _scannedFolders = MutableStateFlow<Map<Long, Set<ScannedFolder>>>(emptyMap())

    /** Folders found when each album was last read, subfolders included. */
    val scannedFolders: StateFlow<Map<Long, Set<ScannedFolder>>> = _scannedFolders.asStateFlow()

    /** Media of the queue in playing order; a favorite may come several times. Empty if never played. */
    fun observeQueueOrder(albumId: Long): Flow<List<Long>> =
        shuffleDao.observeOrder(albumId).distinctUntilChanged()

    /** Where the queue of [albumId] currently stands, on the screen that uses it. */
    suspend fun getQueuePosition(albumId: Long): Int = withContext(Dispatchers.IO) {
        playbackMutex.withLock {
            queuePositionLocked(albumId, shuffleDao.getAllForAlbum(albumId), settingsFlow.first())
        }
    }

    private suspend fun queuePositionLocked(
        albumId: Long,
        queue: List<ShuffleEntryEntity>,
        settings: AppSettings,
    ): Int {
        val state = playbackStateDao.getState()
        return when {
            state?.activeAlbumId == albumId -> resolveCursorLocked(albumId, queue, state)
            settings.lockScreenAlbumId == albumId -> resolveLockScreenCursorLocked(
                albumId,
                queue,
                settingsRepository.getLockScreenPlaybackCursor(),
            )
            else -> queue.indexOfLast { it.played }
        }
    }

    /** One media per non-empty album, to illustrate it. */
    val albumCoversFlow: Flow<Map<Long, MediaItemEntity>> = mediaDao.observeFirstOfEachAlbum()
        .map { covers -> covers.associateBy { it.albumId } }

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
        setOverrideInAllAlbums(mediaId, json.encodeToString(framing), json.encodeToString(filters))
        commandBus.send(WallpaperCommand.RefreshCurrentVisuals)
    }

    suspend fun clearMediaVisualOverride(mediaId: Long) = restoreMediaVisualOverride(mediaId, null, null)

    /** Puts back a customization exactly as it was stored, including "none". */
    suspend fun restoreMediaVisualOverride(
        mediaId: Long,
        framingJson: String?,
        filterJson: String?,
    ) = withContext(Dispatchers.IO) {
        setOverrideInAllAlbums(mediaId, framingJson, filterJson)
        commandBus.send(WallpaperCommand.RefreshCurrentVisuals)
    }

    /**
     * Gives [framing] and [filters] to all the files of [mediaIds]. Each video keeps its own trimming.
     * @return the previous stored customizations, to be handed to [restoreCustomizations] for undo.
     */
    suspend fun copyVisualConfigToMedia(
        mediaIds: Set<Long>,
        framing: FramingConfig,
        filters: FilterConfig,
    ): List<SharedCustomizationPlanner.Row> = withContext(Dispatchers.IO) {
        val filterJson = json.encodeToString(filters)
        val previous = db.withTransaction {
            val all = mediaDao.getAll()
            val keys = all.filter { it.id in mediaIds }
                .mapTo(HashSet()) { SharedCustomizationPlanner.keyOf(it.documentUri) }
            val rows = all.filter { SharedCustomizationPlanner.keyOf(it.documentUri) in keys }
            for (row in rows) {
                val ownFraming = row.framingOverrideJson?.let {
                    runCatching { json.decodeFromString<FramingConfig>(it) }.getOrNull()
                } ?: FramingConfig()
                mediaDao.updateFramingOverride(row.id, json.encodeToString(framing.withTrimmingOf(ownFraming)))
                mediaDao.updateFilterOverride(row.id, filterJson)
            }
            rows.map { it.toCustomizationRow() }
        }
        commandBus.send(WallpaperCommand.RefreshCurrentVisuals)
        previous
    }

    suspend fun restoreCustomizations(previous: List<SharedCustomizationPlanner.Row>) = withContext(Dispatchers.IO) {
        db.withTransaction {
            for (row in previous) {
                mediaDao.updateFramingOverride(row.id, row.framingJson)
                mediaDao.updateFilterOverride(row.id, row.filterJson)
            }
        }
        commandBus.send(WallpaperCommand.RefreshCurrentVisuals)
    }

    /** A customization belongs to the file: every album containing it gets the same one. */
    private suspend fun setOverrideInAllAlbums(mediaId: Long, framingJson: String?, filterJson: String?) {
        db.withTransaction {
            val media = mediaDao.getById(mediaId) ?: return@withTransaction
            for (row in findSameFile(media)) {
                mediaDao.updateFramingOverride(row.id, framingJson)
                mediaDao.updateFilterOverride(row.id, filterJson)
            }
        }
    }

    /** All rows (including [media] itself) pointing to the same file, whatever the album. */
    private suspend fun findSameFile(media: MediaItemEntity): List<MediaItemEntity> {
        val key = SharedCustomizationPlanner.keyOf(media.documentUri)
        return mediaDao.getByUriSuffix(SharedCustomizationPlanner.uriSuffixOf(media.documentUri))
            .filter { SharedCustomizationPlanner.keyOf(it.documentUri) == key }
    }

    private fun MediaItemEntity.toCustomizationRow() =
        SharedCustomizationPlanner.Row(id, documentUri, framingOverrideJson, filterOverrideJson)

    /**
     * One-time upgrade from per-album to shared customizations, keeping the oldest one of each file.
     * If any would be replaced, a full backup is first written to Downloads; without it nothing changes and
     * the upgrade is retried at the next launch.
     * @return number of files whose differing customizations were merged, 0 if there was nothing to report.
     */
    suspend fun unifyCustomizationsOnce(): Int = withContext(Dispatchers.IO) {
        if (settingsRepository.areCustomizationsUnified()) return@withContext 0
        val preview = SharedCustomizationPlanner.planUnification(mediaDao.getAll().map { it.toCustomizationRow() })
        if (preview.conflictCount > 0 && !writeBackupToDownloads(PRE_UNIFICATION_BACKUP_NAME)) return@withContext 0

        if (preview.updates.isNotEmpty()) {
            db.withTransaction {
                val rows = mediaDao.getAll().map { it.toCustomizationRow() }
                for (row in SharedCustomizationPlanner.planUnification(rows).updates) {
                    mediaDao.updateFramingOverride(row.id, row.framingJson)
                    mediaDao.updateFilterOverride(row.id, row.filterJson)
                }
            }
            commandBus.send(WallpaperCommand.RefreshCurrentVisuals)
        }
        settingsRepository.markCustomizationsUnified()
        preview.conflictCount
    }

    /**
     * One-time switch of the plain black backdrops already stored (photos, albums, defaults) to the ambient
     * blur. A full backup is first written to Downloads; without it nothing changes and the switch is retried at
     * the next launch.
     * @return number of files switched, 0 if there was nothing to report.
     */
    suspend fun blurBlackBackdropsOnce(): Int = withContext(Dispatchers.IO) {
        if (settingsRepository.areBlackBackdropsBlurred()) return@withContext 0

        fun blurredJson(framingJson: String?): String? = framingJson
            ?.let { runCatching { json.decodeFromString<FramingConfig>(it) }.getOrNull() }
            ?.let { BlackBackdropUpgrade.blurred(it) }
            ?.let { json.encodeToString(it) }

        val globalFraming = BlackBackdropUpgrade.blurred(settingsFlow.first().globalFraming)
        val hasStoredBlack = globalFraming != null ||
            albumDao.getAllAlbums().any { blurredJson(it.framingOverrideJson) != null } ||
            mediaDao.getAllCustomized().any { blurredJson(it.framingOverrideJson) != null }
        val switchedFiles = HashSet<String>()
        if (hasStoredBlack) {
            if (!writeBackupToDownloads(PRE_BLUR_BACKUP_NAME)) return@withContext 0
            db.withTransaction {
                for (album in albumDao.getAllAlbums()) {
                    blurredJson(album.framingOverrideJson)?.let { albumDao.updateFramingOverride(album.id, it) }
                }
                for (media in mediaDao.getAllCustomized()) {
                    val framingJson = blurredJson(media.framingOverrideJson) ?: continue
                    mediaDao.updateFramingOverride(media.id, framingJson)
                    switchedFiles.add(SharedCustomizationPlanner.keyOf(media.documentUri))
                }
            }
            if (globalFraming != null) settingsRepository.updateGlobalFraming(globalFraming)
            commandBus.send(WallpaperCommand.RefreshCurrentVisuals)
        }
        settingsRepository.markBlackBackdropsBlurred()
        switchedFiles.size
    }

    /** Apps may add their own files to Downloads without any permission (Android 10+). */
    private suspend fun writeBackupToDownloads(fileName: String): Boolean {
        val resolver = appContext.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, "application/json")
        }
        val uri = runCatching {
            resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
        }.getOrNull() ?: return false
        val written = writeBackupToUri(uri, buildFullBackupDocument()).isSuccess
        if (!written) runCatching { resolver.delete(uri, null, null) }
        return written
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
     * Inserts/moves [requested] into the active album's shuffle queue right after the currently playing
     * wallpaper (and right before the scheduled next one) without duplicates, then displays it immediately.
     */
    suspend fun startFromMediaNow(requested: MediaItemEntity): Int = withContext(Dispatchers.IO) {
        val targetPos = playbackMutex.withLock {
            val activeAlbum = albumDao.getActiveAlbum()
            // If the active album also contains this file, stay in it instead of switching albums
            val media = if (activeAlbum == null || activeAlbum.id == requested.albumId) {
                requested
            } else {
                findSameFile(requested).firstOrNull { it.albumId == activeAlbum.id } ?: requested
            }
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
                .filter { it.framingOverrideJson != null || it.filterOverrideJson != null || it.isFavorite }
                .map { MediaOverrideBackup(it.documentUri, it.framingOverrideJson, it.filterOverrideJson, it.isFavorite) }
            val backup = album?.let { DeletedBackup.DeletedAlbum(it, sources, overrides) }

            val wasActive = album?.isActive == true
            val wasLockScreenAlbum = settingsFlow.first().lockScreenAlbumId == albumId
            albumDao.deleteAlbum(albumId)

            if (wasLockScreenAlbum) {
                settingsRepository.setLockScreenAlbumId(null)
            }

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
            } else if (wasLockScreenAlbum) {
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
                        favoriteWeight = backup.album.favoriteWeight,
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
        var restoredAnyFavorite = false
        for (ov in overrides) {
            val media = byUri[ov.documentUri] ?: continue
            if (ov.framingOverrideJson != null) {
                mediaDao.updateFramingOverride(media.id, ov.framingOverrideJson)
            }
            if (ov.filterOverrideJson != null) {
                mediaDao.updateFilterOverride(media.id, ov.filterOverrideJson)
            }
            if (ov.isFavorite) {
                mediaDao.setFavorite(media.id, true)
                restoredAnyFavorite = true
            }
        }
        if (restoredAnyFavorite) {
            playbackMutex.withLock {
                rebalanceFavoritesInUpcomingTailLocked(albumId, settingsFlow.first())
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
        val allAlbums = albumDao.getAllAlbums().map { buildBackupAlbum(it, currentSettings) }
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
        val currentSettings = settingsFlow.first()
        BackupDocument(
            format = BackupDocument.BACKUP_FORMAT_ID,
            schemaVersion = BackupDocument.CURRENT_SCHEMA_VERSION,
            appVersion = BuildConfig.VERSION_NAME,
            exportedAtEpochMs = System.currentTimeMillis(),
            kind = BackupKind.ALBUM,
            settings = null,
            albums = listOf(buildBackupAlbum(album, currentSettings)),
        )
    }

    private suspend fun buildBackupAlbum(album: AlbumEntity, settings: AppSettings): BackupAlbum {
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
            if (framing != null || filters != null || pending.isFavorite) {
                overridesByUri[pending.documentUri] = BackupMediaOverride(
                    documentUri = pending.documentUri,
                    displayName = pending.displayName,
                    mediaType = pending.mediaType,
                    sizeBytes = pending.sizeBytes,
                    relativePathHint = pending.relativePathHint
                        ?: BackupMediaMatcher.extractRelativePathHint(pending.documentUri),
                    framingOverride = framing,
                    filterOverride = filters,
                    isFavorite = pending.isFavorite,
                )
            }
        }
        // Live media overrides take priority over any older pending entry
        for (media in mediaDao.getAllForAlbum(album.id)) {
            if (media.framingOverrideJson == null && media.filterOverrideJson == null && !media.isFavorite) continue
            val framing = media.framingOverrideJson?.let {
                runCatching { json.decodeFromString<FramingConfig>(it) }.getOrNull()
            }
            val filters = media.filterOverrideJson?.let {
                runCatching { json.decodeFromString<FilterConfig>(it) }.getOrNull()
            }
            if (framing != null || filters != null || media.isFavorite) {
                overridesByUri[media.documentUri] = BackupMediaOverride(
                    documentUri = media.documentUri,
                    displayName = media.displayName,
                    mediaType = media.mediaType,
                    sizeBytes = media.sizeBytes,
                    relativePathHint = BackupMediaMatcher.extractRelativePathHint(media.documentUri),
                    framingOverride = framing,
                    filterOverride = filters,
                    isFavorite = media.isFavorite,
                )
            }
        }

        return BackupAlbum(
            name = album.name,
            isActive = album.isActive,
            isLockScreenAlbum = album.id == settings.lockScreenAlbumId,
            framingOverride = album.framingOverrideJson?.let {
                runCatching { json.decodeFromString<FramingConfig>(it) }.getOrNull()
            },
            filterOverride = album.filterOverrideJson?.let {
                runCatching { json.decodeFromString<FilterConfig>(it) }.getOrNull()
            },
            favoriteWeight = resolveFavoriteWeight(album.favoriteWeight, settings.favoriteWeight),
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
                val bytes = input.readNBytes(maxBytes + 1)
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
        var desiredLockScreenAlbumId: Long? = null

        if (importAlbums && document.albums.isNotEmpty()) {
            if (mode == BackupImportMode.REPLACE_ALL) {
                // Intentionally keep persisted SAF permissions intact so re-imported folders stay usable immediately
                albumDao.getAllAlbums().forEach { albumDao.deleteAlbum(it.id) }
            }

            val persistedUris = getPersistedReadUriSet()

            for (backupAlbum in document.albums) {
                val framingJson = backupAlbum.framingOverride?.let { json.encodeToString(it) }
                val filterJson = backupAlbum.filterOverride?.let { json.encodeToString(it) }
                val favoriteWeight = document.favoriteWeightOf(backupAlbum)

                val albumId: Long = when (mode) {
                    BackupImportMode.MERGE -> {
                        val existing = albumDao.findByNameIgnoreCase(backupAlbum.name.trim())
                        if (existing != null) {
                            if (framingJson != null) albumDao.updateFramingOverride(existing.id, framingJson)
                            if (filterJson != null) albumDao.updateFilterOverride(existing.id, filterJson)
                            if (favoriteWeight != null) updateFavoriteWeight(existing.id, favoriteWeight)
                            existing.id
                        } else {
                            albumDao.insertAlbum(
                                AlbumEntity(
                                    name = backupAlbum.name.trim().ifBlank { appContext.getString(R.string.album_imported_default_name) },
                                    isActive = false,
                                    framingOverrideJson = framingJson,
                                    filterOverrideJson = filterJson,
                                    favoriteWeight = favoriteWeight,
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
                                favoriteWeight = favoriteWeight,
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
                                favoriteWeight = favoriteWeight,
                            )
                        )
                    }
                }

                if (primaryAlbumId == null) primaryAlbumId = albumId
                if (backupAlbum.isActive && desiredActiveAlbumId == null) {
                    desiredActiveAlbumId = albumId
                }
                if (backupAlbum.isLockScreenAlbum && desiredLockScreenAlbumId == null) {
                    desiredLockScreenAlbumId = albumId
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
                    if (ovFraming == null && ovFilters == null && !ov.isFavorite) return@mapNotNull null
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
                        isFavorite = ov.isFavorite,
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
            if (desiredLockScreenAlbumId != null) {
                settingsRepository.setLockScreenAlbumId(desiredLockScreenAlbumId)
            } else if (mode == BackupImportMode.REPLACE_ALL) {
                settingsRepository.setLockScreenAlbumId(null)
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
                .filter { it.framingOverrideJson != null || it.filterOverrideJson != null || it.isFavorite }
                .map { MediaOverrideBackup(it.documentUri, it.framingOverrideJson, it.filterOverrideJson, it.isFavorite) }
            val backup = DeletedBackup.DeletedSource(source = source, mediaOverrides = overrides)

            sourceDao.deleteSource(source.id)
            val result = syncAlbum(source.albumId)
            val activeAlbum = albumDao.getActiveAlbum()
            if (activeAlbum?.id == source.albumId) {
                commandBus.send(WallpaperCommand.ReloadActiveAlbum)
            }
            result to backup
        }

    /**
     * Reads the folders of [albumId] again and updates the album and its queue.
     * @param isAutomatic when the user did not ask for it, a folder that suddenly reads as empty is taken for
     * unreadable, because removing its media would also remove their customizations.
     */
    suspend fun syncAlbum(albumId: Long, isAutomatic: Boolean = false): SyncResult = withContext(Dispatchers.IO) {
        syncMutex.withLock { syncAlbumLocked(albumId, isAutomatic) }
    }

    /** @return null if the album no longer exists, or was read less than [minAgeMs] ago. */
    suspend fun syncAlbumAutomatically(albumId: Long, minAgeMs: Long): SyncResult? = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            val album = albumDao.getAlbumById(albumId) ?: return@withLock null
            if (System.currentTimeMillis() - album.lastSyncedAt in 0L until minAgeMs) return@withLock null
            syncAlbumLocked(albumId, isAutomatic = true)
        }
    }

    private suspend fun syncAlbumLocked(albumId: Long, isAutomatic: Boolean): SyncResult {
        val sources = sourceDao.getSources(albumId)
        val scannedByUri = LinkedHashMap<String, io.github.ultimatewallpapers.data.saf.ScannedMedia>(1024)
        val unavailableSourceIds = HashSet<Long>()
        val folders = HashSet<ScannedFolder>()
        for (source in sources) {
            val scan = scanner.scanSource(source)
            if (!scan.isComplete) unavailableSourceIds.add(source.id)
            folders.addAll(scan.folders)
            for (item in scan.items) {
                if (!scannedByUri.containsKey(item.documentUri)) {
                    scannedByUri[item.documentUri] = item
                }
            }
        }

        _scannedFolders.update { it + (albumId to folders) }

        val existingItems = mediaDao.getAllForAlbum(albumId)
        val existingByUri = existingItems.associateBy { it.documentUri }

        val toInsert = ArrayList<MediaItemEntity>()
        val toUpdate = ArrayList<MediaItemEntity>()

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

        val knownMedia = existingItems.map { SyncRemovalPlanner.KnownMedia(it.id, it.sourceId, it.documentUri) }
        if (isAutomatic) {
            val folderSourceIds = sources.filter { it.sourceType == SourceType.FOLDER }.mapTo(HashSet()) { it.id }
            unavailableSourceIds += SyncRemovalPlanner.sourcesLosingEverything(knownMedia, scannedByUri.keys)
                .filter { it in folderSourceIds }
        }
        val toDeleteIds = SyncRemovalPlanner.idsToRemove(
            known = knownMedia,
            scannedUris = scannedByUri.keys,
            unavailableSourceIds = unavailableSourceIds,
        ).toHashSet()

        val insertedIds = ArrayList<Long>(toInsert.size)
        var appliedPendingOverrides = 0
        var mediaIdBeforeSync: Long? = null
        // Hold the playback lock so a rotation happening mid-sync cannot be overwritten by a stale queue
        playbackMutex.withLock {
            db.withTransaction {
                mediaIdBeforeSync = playbackStateDao.getState()?.currentMediaId
                if (toDeleteIds.isNotEmpty()) {
                    toDeleteIds.chunked(500).forEach { mediaDao.deleteByIds(it) }
                }
                if (toInsert.isNotEmpty()) {
                    val customizations = SharedCustomizationPlanner.oldestByKey(
                        mediaDao.getAllCustomized().map { it.toCustomizationRow() },
                    )
                    val customizedInserts = toInsert.map { item ->
                        val shared = customizations[SharedCustomizationPlanner.keyOf(item.documentUri)]
                        item.copy(
                            framingOverrideJson = shared?.framingJson,
                            filterOverrideJson = shared?.filterJson,
                        )
                    }
                    customizedInserts.chunked(500).forEach { chunk ->
                        insertedIds.addAll(mediaDao.insertAll(chunk).filter { it > 0L })
                    }
                }
                if (toUpdate.isNotEmpty()) {
                    toUpdate.chunked(500).forEach { chunk ->
                        // Read again: the user may have edited these media since the folders were read
                        val latest = mediaDao.getByIds(chunk.map { it.id }).associateBy { it.id }
                        mediaDao.updateAll(
                            chunk.mapNotNull { item ->
                                latest[item.id]?.copy(
                                    sourceId = item.sourceId,
                                    displayName = item.displayName,
                                    mimeType = item.mimeType,
                                    sizeBytes = item.sizeBytes,
                                    lastModified = item.lastModified,
                                )
                            },
                        )
                    }
                }

                appliedPendingOverrides = applyPendingOverridesLocked(albumId)
                reconcileQueueAfterSyncLocked(
                    albumId = albumId,
                    insertedIds = insertedIds,
                    favoriteWeight = favoriteWeightOf(albumId, settingsFlow.first()),
                    rebalanceFavorites = appliedPendingOverrides > 0,
                )
                albumDao.updateLastSyncedAt(albumId, System.currentTimeMillis())
            }
        }

        val finalTotal = mediaDao.countForAlbum(albumId)
        val activeAlbum = albumDao.getActiveAlbum()
        if (activeAlbum?.id == albumId) {
            if (addedPhotos + addedVideos > 0 || toDeleteIds.isNotEmpty()) {
                // Compare with the media shown before the sync: reconciling already moved the cursor
                val shownId = mediaIdBeforeSync
                if (shownId == null || shownId in toDeleteIds) {
                    commandBus.send(WallpaperCommand.ReloadActiveAlbum)
                }
            }
            if (appliedPendingOverrides > 0) {
                commandBus.send(WallpaperCommand.RefreshCurrentVisuals)
            }
        }

        return SyncResult(
            albumId = albumId,
            addedPhotos = addedPhotos,
            addedVideos = addedVideos,
            removedCount = toDeleteIds.size,
            totalCount = finalTotal,
            unavailableSourceCount = unavailableSourceIds.size,
        )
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
            if (rule.isFavorite) {
                mediaDao.setFavorite(mediaId, true)
            }
            consumedIds.add(pendingId)
        }
        if (consumedIds.isNotEmpty()) {
            consumedIds.chunked(500).forEach { pendingOverrideDao.deleteByIds(it) }
        }
        return consumedIds.size
    }

    /**
     * Keeps the single-cursor shuffle queue densely indexed (0..N-1), preserving favorite
     * weighting and mixing newly added media into the upcoming unplayed tail.
     * Never reorders the media already waiting in the queue.
     */
    private suspend fun reconcileQueueAfterSyncLocked(
        albumId: Long,
        insertedIds: List<Long>,
        favoriteWeight: Int,
        rebalanceFavorites: Boolean = false,
    ) {
        val allValidIds = mediaDao.getAllIdsForAlbum(albumId).toHashSet()
        if (allValidIds.isEmpty()) {
            shuffleDao.clearForAlbum(albumId)
            return
        }

        val favoriteIds = mediaDao.getFavoriteIdsForAlbum(albumId).toSet()
        val effectiveWeight = ShuffleQueuePlanner.effectiveFavoriteWeight(
            allIds = allValidIds,
            favoriteIds = favoriteIds,
            favoriteWeight = favoriteWeight,
        )

        val state = playbackStateDao.getState()
        val existingQueue = shuffleDao.getAllForAlbum(albumId)
            .filter { it.mediaId in allValidIds }

        if (existingQueue.isEmpty()) {
            val freshOrder = ShuffleQueuePlanner.buildNonRepeatingCycle(
                allIds = allValidIds.toList(),
                favoriteIds = favoriteIds,
                favoriteWeight = favoriteWeight,
            )
            val entries = freshOrder.mapIndexed { idx, mediaId ->
                ShuffleEntryEntity(albumId = albumId, position = idx, mediaId = mediaId, played = false)
            }
            shuffleDao.replaceQueue(albumId, entries)
            return
        }

        val seenInQueue = existingQueue.map { it.mediaId }.toHashSet()
        val missingIds = allValidIds.filter { it !in seenInQueue }
        val toMixIn = (insertedIds.filter { it in allValidIds && it !in seenInQueue } + missingIds).distinct()

        val isDense = existingQueue.withIndex().all { (index, entry) -> entry.position == index }
        if (toMixIn.isEmpty() && !rebalanceFavorites && isDense) return

        // Find current cursor index cleanly
        val currentIdx = if (state?.activeAlbumId == albumId && state.currentMediaId != null) {
            ShuffleQueuePlanner.locateCursorAfterRemovals(
                positions = existingQueue.map { it.position },
                mediaIds = existingQueue.map { it.mediaId },
                currentPosition = state.currentQueuePosition,
                currentMediaId = state.currentMediaId,
            )
        } else {
            existingQueue.indexOfLast { it.played }.coerceAtLeast(-1)
        }

        val playedPart = if (currentIdx >= 0) existingQueue.subList(0, currentIdx + 1) else emptyList()
        val unplayedPart = if (currentIdx + 1 < existingQueue.size) {
            existingQueue.subList(currentIdx + 1, existingQueue.size).map { it.mediaId }
        } else {
            emptyList()
        }

        val expandedToMixIn = ArrayList<Long>(toMixIn.size)
        for (id in toMixIn) {
            val count = if (effectiveWeight > 1 && id in favoriteIds) effectiveWeight else 1
            repeat(count) { expandedToMixIn.add(id) }
        }
        // Slip new media between the upcoming ones without changing their relative order
        val upcoming = ShuffleQueuePlanner.insertAtRandomPositions(unplayedPart, expandedToMixIn).toMutableList()

        if (rebalanceFavorites) {
            rebalanceTailCountsInPlace(
                allIds = allValidIds,
                favoriteIds = favoriteIds,
                effectiveWeight = effectiveWeight,
                playedIds = playedPart.map { it.mediaId },
                unplayedTail = upcoming,
            )
        }

        val mixedTail = ShuffleQueuePlanner.spaceOutWithoutAdjacents(
            items = upcoming,
            precedingId = playedPart.lastOrNull()?.mediaId,
        )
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
     * Toggles [MediaItemEntity.isFavorite] and adjusts the unplayed tail of the album's shuffle
     * queue without ever interrupting or moving the currently playing media.
     */
    suspend fun toggleMediaFavorite(mediaId: Long): Boolean = withContext(Dispatchers.IO) {
        playbackMutex.withLock {
            val media = mediaDao.getById(mediaId) ?: return@withLock false
            val newFavorite = !media.isFavorite
            mediaDao.setFavorite(mediaId, newFavorite)
            val currentSettings = settingsFlow.first()
            rebalanceFavoritesInUpcomingTailLocked(media.albumId, currentSettings)
            newFavorite
        }
    }

    /** Saves how often favorites come back in this album and adjusts the media it has yet to show. */
    suspend fun updateFavoriteWeight(albumId: Long, weight: Int) = withContext(Dispatchers.IO) {
        playbackMutex.withLock {
            albumDao.updateFavoriteWeight(albumId, weight.coerceIn(MIN_FAVORITE_WEIGHT, MAX_FAVORITE_WEIGHT))
            rebalanceFavoritesInUpcomingTailLocked(albumId, settingsFlow.first())
        }
    }

    private suspend fun favoriteWeightOf(albumId: Long, settings: AppSettings): Int =
        resolveFavoriteWeight(albumDao.getAlbumById(albumId)?.favoriteWeight, settings.favoriteWeight)

    private suspend fun rebalanceFavoritesInUpcomingTailLocked(
        albumId: Long,
        settings: AppSettings,
    ) {
        val queue = shuffleDao.getAllForAlbum(albumId)
        if (queue.isEmpty()) return

        val allIds = mediaDao.getAllIdsForAlbum(albumId)
        if (allIds.size <= 1) return

        val favoriteIds = mediaDao.getFavoriteIdsForAlbum(albumId).toSet()
        val effectiveWeight = ShuffleQueuePlanner.effectiveFavoriteWeight(
            allIds = allIds,
            favoriteIds = favoriteIds,
            favoriteWeight = favoriteWeightOf(albumId, settings),
        )

        val currentPos = queuePositionLocked(albumId, queue, settings)

        val playedHead = if (currentPos >= 0) queue.subList(0, currentPos + 1) else emptyList()
        val unplayedTail = if (currentPos + 1 < queue.size) {
            queue.subList(currentPos + 1, queue.size).map { it.mediaId }.toMutableList()
        } else {
            mutableListOf()
        }

        val changed = rebalanceTailCountsInPlace(
            allIds = allIds,
            favoriteIds = favoriteIds,
            effectiveWeight = effectiveWeight,
            playedIds = playedHead.map { it.mediaId },
            unplayedTail = unplayedTail,
        )
        if (!changed) return

        val spacedTail = ShuffleQueuePlanner.spaceOutWithoutAdjacents(
            items = unplayedTail,
            precedingId = playedHead.lastOrNull()?.mediaId,
        )

        val rebuilt = ArrayList<ShuffleEntryEntity>(playedHead.size + spacedTail.size)
        playedHead.forEachIndexed { idx, entry ->
            rebuilt.add(
                ShuffleEntryEntity(
                    albumId = albumId,
                    position = idx,
                    mediaId = entry.mediaId,
                    played = true,
                )
            )
        }
        spacedTail.forEachIndexed { offset, id ->
            rebuilt.add(
                ShuffleEntryEntity(
                    albumId = albumId,
                    position = playedHead.size + offset,
                    mediaId = id,
                    played = false,
                )
            )
        }
        shuffleDao.replaceQueue(albumId, rebuilt)
    }

    private fun rebalanceTailCountsInPlace(
        allIds: Collection<Long>,
        favoriteIds: Set<Long>,
        effectiveWeight: Int,
        playedIds: List<Long>,
        unplayedTail: MutableList<Long>,
    ): Boolean {
        val playedCounts = HashMap<Long, Int>()
        for (id in playedIds) {
            playedCounts[id] = (playedCounts[id] ?: 0) + 1
        }
        val tailCounts = HashMap<Long, Int>()
        for (id in unplayedTail) {
            tailCounts[id] = (tailCounts[id] ?: 0) + 1
        }

        var changed = false
        for (id in allIds) {
            val targetTotal = if (effectiveWeight > 1 && id in favoriteIds) effectiveWeight else 1
            val playedCount = playedCounts[id] ?: 0
            val desiredUnplayed = (targetTotal - playedCount).coerceAtLeast(0)
            val currentUnplayed = tailCounts[id] ?: 0

            if (currentUnplayed < desiredUnplayed) {
                val toAdd = desiredUnplayed - currentUnplayed
                changed = true
                // Insert new occurrences spaced across the remaining tail rather than bunched at the end
                for (k in 0 until toAdd) {
                    val insertPos = if (unplayedTail.isEmpty()) {
                        0
                    } else {
                        val segment = (unplayedTail.size + 1).toFloat() / (toAdd + 1).toFloat()
                        ((k + 1) * segment).toInt().coerceIn(0, unplayedTail.size)
                    }
                    unplayedTail.add(insertPos, id)
                }
            } else if (currentUnplayed > desiredUnplayed) {
                var toRemove = currentUnplayed - desiredUnplayed
                changed = true
                // Remove excess occurrences from the back so earliest upcoming play is preserved
                val iter = unplayedTail.listIterator(unplayedTail.size)
                while (iter.hasPrevious() && toRemove > 0) {
                    if (iter.previous() == id) {
                        iter.remove()
                        toRemove--
                    }
                }
            }
        }
        return changed
    }

    private suspend fun buildWeightedCycleLocked(
        albumId: Long,
        allIds: List<Long>,
        recentMediaIds: List<Long> = emptyList(),
    ): List<Long> {
        val favoriteIds = mediaDao.getFavoriteIdsForAlbum(albumId).toSet()
        return ShuffleQueuePlanner.buildNonRepeatingCycle(
            allIds = allIds,
            recentMediaIds = recentMediaIds,
            favoriteIds = favoriteIds,
            favoriteWeight = favoriteWeightOf(albumId, settingsFlow.first()),
        )
    }

    /**
     * Refreshes the random order of upcoming unplayed media on app restart while strictly
     * preserving already shown items and favorite weighting.
     */
    suspend fun reshuffleUpcomingActiveAlbum(forceFullCycle: Boolean = false) = withContext(Dispatchers.IO) {
        playbackMutex.withLock {
            val activeAlbum = albumDao.getActiveAlbum() ?: return@withLock
            val allIds = mediaDao.getAllIdsForAlbum(activeAlbum.id)
            if (allIds.size <= 1) return@withLock

            val state = playbackStateDao.getState()
            val currentMediaId = if (state?.activeAlbumId == activeAlbum.id) state.currentMediaId else null

            if (forceFullCycle) {
                val weightedCycle = buildWeightedCycleLocked(activeAlbum.id, allIds).toMutableList()
                val newOrder = if (currentMediaId != null && currentMediaId in allIds) {
                    val idx = weightedCycle.indexOf(currentMediaId)
                    if (idx >= 0) weightedCycle.removeAt(idx)
                    listOf(currentMediaId) + ShuffleQueuePlanner.spaceOutWithoutAdjacents(
                        items = weightedCycle,
                        precedingId = currentMediaId,
                    )
                } else {
                    weightedCycle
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
                val fresh = buildWeightedCycleLocked(activeAlbum.id, allIds)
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
                val newOrder = buildWeightedCycleLocked(activeAlbum.id, allIds, recentMediaIds = recentIds)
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

        val order = buildWeightedCycleLocked(albumId, allIds, recentMediaIds = recentIds)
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

    suspend fun syncAlbumIfNeverScanned(albumId: Long) = withContext(Dispatchers.IO) {
        val album = albumDao.getAlbumById(albumId) ?: return@withContext
        if (album.lastSyncedAt == 0L) {
            syncAlbum(albumId)
        }
    }

    suspend fun getActiveAlbumId(): Long? = withContext(Dispatchers.IO) {
        albumDao.getActiveAlbum()?.id
    }

    suspend fun getCurrentLockScreenMedia(lockAlbumId: Long): MediaItemEntity? = withContext(Dispatchers.IO) {
        playbackMutex.withLock {
            val queue = ensureQueueReadyLocked(lockAlbumId, recentIds = emptyList())
            if (queue.isEmpty()) return@withLock null

            val cursor = settingsRepository.getLockScreenPlaybackCursor()
            val pos = resolveLockScreenCursorLocked(lockAlbumId, queue, cursor)
            val entry = queue[pos]
            val media = mediaDao.getById(entry.mediaId) ?: return@withLock null

            if (cursor.mediaId != media.id || cursor.queuePosition != pos) {
                shuffleDao.markPlayedUpTo(lockAlbumId, pos)
                settingsRepository.saveLockScreenPlaybackCursor(lockAlbumId, pos, media.id)
            }
            media
        }
    }

    suspend fun advanceLockScreenMedia(lockAlbumId: Long): MediaItemEntity? = withContext(Dispatchers.IO) {
        playbackMutex.withLock {
            var queue = ensureQueueReadyLocked(lockAlbumId, recentIds = emptyList())
            if (queue.isEmpty()) return@withLock null

            if (queue.size == 1) {
                val single = mediaDao.getById(queue[0].mediaId) ?: return@withLock null
                shuffleDao.markPlayedUpTo(lockAlbumId, 0)
                settingsRepository.saveLockScreenPlaybackCursor(lockAlbumId, 0, single.id)
                return@withLock single
            }

            val cursor = settingsRepository.getLockScreenPlaybackCursor()
            val targetPos: Int
            if (cursor.albumId != lockAlbumId || cursor.mediaId == null) {
                targetPos = 0
            } else {
                val currentPos = resolveLockScreenCursorLocked(lockAlbumId, queue, cursor)
                val nextPos = currentPos + 1
                if (nextPos < queue.size) {
                    targetPos = nextPos
                } else {
                    val recentIds = queue.takeLast(5).reversed().map { it.mediaId }
                    val allIds = mediaDao.getAllIdsForAlbum(lockAlbumId)
                    if (allIds.isEmpty()) return@withLock null
                    val newOrder = buildWeightedCycleLocked(lockAlbumId, allIds, recentMediaIds = recentIds)
                    val newEntries = newOrder.mapIndexed { idx, id ->
                        ShuffleEntryEntity(albumId = lockAlbumId, position = idx, mediaId = id, played = idx == 0)
                    }
                    shuffleDao.replaceQueue(lockAlbumId, newEntries)
                    queue = newEntries
                    targetPos = 0
                }
            }

            val targetEntry = queue[targetPos]
            val media = mediaDao.getById(targetEntry.mediaId) ?: return@withLock null
            shuffleDao.markPlayedUpTo(lockAlbumId, targetPos)
            settingsRepository.saveLockScreenPlaybackCursor(lockAlbumId, targetPos, media.id)
            media
        }
    }

    private fun resolveLockScreenCursorLocked(
        lockAlbumId: Long,
        queue: List<ShuffleEntryEntity>,
        cursor: LockScreenPlaybackCursor,
    ): Int {
        if (queue.isEmpty()) return 0
        if (cursor.albumId == lockAlbumId) {
            val pos = cursor.queuePosition
            if (pos in queue.indices && (cursor.mediaId == null || queue[pos].mediaId == cursor.mediaId)) {
                return pos
            }
            if (cursor.mediaId != null) {
                val found = queue.indexOfFirst { it.mediaId == cursor.mediaId }
                if (found >= 0) return found
            }
            return pos.coerceIn(0, queue.lastIndex)
        }
        return 0
    }

    suspend fun getPlaybackState(): PlaybackStateEntity = withContext(Dispatchers.IO) {
        playbackStateDao.getState() ?: PlaybackStateEntity()
    }

    /** Ignored if playback already moved on from [mediaId], so a late save cannot corrupt the next media. */
    suspend fun savePlaybackProgress(
        mediaId: Long,
        videoPositionMs: Long,
        accumulatedUnlockedMs: Long,
    ) = withContext(Dispatchers.IO) {
        playbackMutex.withLock {
            val state = playbackStateDao.getState() ?: return@withLock
            if (state.currentMediaId != mediaId) return@withLock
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

    private companion object {
        const val PRE_UNIFICATION_BACKUP_NAME = "UltimateWallpapers-avant-fusion.json"
        const val PRE_BLUR_BACKUP_NAME = "UltimateWallpapers-before-blur.json"
    }
}
