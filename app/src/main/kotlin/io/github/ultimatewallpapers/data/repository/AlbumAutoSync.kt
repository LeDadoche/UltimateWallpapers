// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers.data.repository

import android.content.ContentProviderClient
import android.content.Context
import android.database.ContentObserver
import android.database.Cursor
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import android.util.Log
import io.github.ultimatewallpapers.data.model.SyncResult
import io.github.ultimatewallpapers.data.saf.ScannedFolder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Keeps the albums in use up to date without the user having to refresh them: they are read again whenever
 * the app is opened, and as soon as Android reports a change in one of their folders.
 *
 * Nothing is polled. Reports only come while a listing of the folder is kept open, and may be missing for
 * some storages, which is what reading again on opening makes up for.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AlbumAutoSync(
    context: Context,
    private val repository: WallpaperRepository,
) {
    private class Watch(val client: ContentProviderClient, val cursor: Cursor)

    private val resolver = context.applicationContext.contentResolver
    private val handler = Handler(Looper.getMainLooper())

    // A single thread at a time, so that the watches need no lock
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val watches = HashMap<ScannedFolder, Watch>()

    private val isAppVisible = MutableStateFlow(false)
    private val openings = MutableStateFlow(0)

    /** Album open in the app, followed too while the app is visible. */
    val openedAlbumId = MutableStateFlow<Long?>(null)

    private val changedFolders = MutableStateFlow<Set<ScannedFolder>>(emptySet())
    private val changeSignal = MutableSharedFlow<Unit>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    private val _changes = MutableSharedFlow<SyncResult>(extraBufferCapacity = 8)

    /** Automatic updates that did add or remove media. */
    val changes: SharedFlow<SyncResult> = _changes.asSharedFlow()

    private val followedAlbums: Flow<Set<Long>> = combine(
        isAppVisible,
        repository.commandBus.status.map { it.isServiceRunning }.distinctUntilChanged(),
        repository.activeAlbumFlow.map { it?.id }.distinctUntilChanged(),
        repository.settingsFlow.map { it.lockScreenAlbumId }.distinctUntilChanged(),
        openedAlbumId,
    ) { isVisible, isWallpaperRunning, homeId, lockId, openedId ->
        if (isVisible || isWallpaperRunning) {
            setOfNotNull(homeId, lockId, openedId.takeIf { isVisible })
        } else {
            emptySet()
        }
    }.distinctUntilChanged()

    fun start() {
        scope.launch {
            combine(followedAlbums, openings) { albums, opening -> albums to opening }
                .collectLatest { (albums, _) ->
                    delay(OPENING_DELAY_MS)
                    albums.forEach { sync(it, minAgeMs = RECENT_SYNC_MS) }
                }
        }
        scope.launch {
            combine(followedAlbums, repository.scannedFolders) { albums, folders ->
                albums.flatMapTo(LinkedHashSet()) { folders[it].orEmpty() }
            }
                .distinctUntilChanged()
                .collect { watch(it) }
        }
        scope.launch {
            // Copying many files reports many changes: wait until it settles
            changeSignal.collectLatest {
                delay(SETTLE_DELAY_MS)
                syncChangedFolders()
            }
        }
    }

    fun onAppVisible() {
        isAppVisible.value = true
        openings.update { it + 1 }
    }

    fun onAppHidden() {
        isAppVisible.value = false
    }

    private suspend fun syncChangedFolders() {
        val folders = changedFolders.value
        changedFolders.update { it - folders }
        try {
            repository.scannedFolders.value
                .filterValues { scanned -> scanned.any { it in folders } }
                .keys
                .forEach { sync(it, minAgeMs = 0L) }
        } catch (e: CancellationException) {
            // Interrupted by a newer change, which must not make these ones forgotten
            changedFolders.update { it + folders }
            throw e
        }
    }

    private suspend fun sync(albumId: Long, minAgeMs: Long) {
        val result = try {
            repository.syncAlbumAutomatically(albumId, minAgeMs)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Typically an album or a source removed while its folders were being read
            Log.w(TAG, "Automatic update failed", e)
            null
        }
        if (result != null && (result.totalAdded > 0 || result.removedCount > 0)) _changes.emit(result)
    }

    private fun watch(wanted: Set<ScannedFolder>) {
        val folders = wanted.take(MAX_WATCHED_FOLDERS).toSet()
        val isUpdate = watches.keys.any { it in folders }
        (watches.keys - folders).forEach { folder -> watches.remove(folder)?.close() }
        val added = folders.filter { it !in watches && open(it) }
        // A folder that just appeared may have been filled before it was watched
        if (isUpdate) added.forEach(::onFolderChanged)
    }

    private fun open(folder: ScannedFolder): Boolean = runCatching {
        val treeUri = Uri.parse(folder.treeUri)
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, folder.documentId)
        // Unstable: Android would otherwise kill this process, hence the wallpaper, along with the provider
        val client = resolver.acquireUnstableContentProviderClient(uri) ?: return false
        val cursor = runCatching {
            client.query(uri, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID), null, null, null)
        }.getOrNull()
        if (cursor == null) {
            client.close()
            return false
        }
        cursor.registerContentObserver(
            object : ContentObserver(handler) {
                override fun onChange(selfChange: Boolean) = onFolderChanged(folder)
            },
        )
        watches[folder] = Watch(client, cursor)
        true
    }.getOrDefault(false)

    private fun Watch.close() {
        runCatching { cursor.close() }
        runCatching { client.close() }
    }

    private fun onFolderChanged(folder: ScannedFolder) {
        changedFolders.update { it + folder }
        changeSignal.tryEmit(Unit)
    }

    private companion object {
        const val TAG = "AlbumAutoSync"
        const val OPENING_DELAY_MS = 500L
        const val SETTLE_DELAY_MS = 2_000L

        /** An album read this recently is not read again on opening. */
        const val RECENT_SYNC_MS = 3_000L
        const val MAX_WATCHED_FOLDERS = 100
    }
}
