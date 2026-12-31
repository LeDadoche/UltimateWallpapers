// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AlbumDao {
    @Query(
        """
        SELECT
            a.id AS id,
            a.name AS name,
            a.isActive AS isActive,
            a.lastSyncedAt AS lastSyncedAt,
            a.favoriteWeight AS favoriteWeight,
            (SELECT COUNT(*) FROM media_items m WHERE m.albumId = a.id AND m.mediaType = 'PHOTO') AS photoCount,
            (SELECT COUNT(*) FROM media_items m WHERE m.albumId = a.id AND m.mediaType = 'VIDEO') AS videoCount,
            (SELECT COUNT(*) FROM album_sources s WHERE s.albumId = a.id) AS sourceCount
        FROM albums a
        ORDER BY a.isActive DESC, a.id ASC
        """
    )
    fun observeAlbumSummaries(): Flow<List<AlbumSummary>>

    @Query("SELECT * FROM albums WHERE isActive = 1 LIMIT 1")
    fun observeActiveAlbum(): Flow<AlbumEntity?>

    @Query("SELECT * FROM albums WHERE isActive = 1 LIMIT 1")
    suspend fun getActiveAlbum(): AlbumEntity?

    @Query("SELECT * FROM albums ORDER BY isActive DESC, id ASC")
    suspend fun getAllAlbums(): List<AlbumEntity>

    @Query("SELECT * FROM albums WHERE LOWER(name) = LOWER(:name) LIMIT 1")
    suspend fun findByNameIgnoreCase(name: String): AlbumEntity?

    @Query("SELECT * FROM albums WHERE id = :albumId LIMIT 1")
    suspend fun getAlbumById(albumId: Long): AlbumEntity?

    @Query("SELECT COUNT(*) FROM albums")
    suspend fun countAlbums(): Int

    @Insert
    suspend fun insertAlbum(album: AlbumEntity): Long

    @Query("UPDATE albums SET isActive = CASE WHEN id = :albumId THEN 1 ELSE 0 END")
    suspend fun setActiveAlbum(albumId: Long)

    @Query("UPDATE albums SET name = :name WHERE id = :albumId")
    suspend fun renameAlbum(albumId: Long, name: String)

    @Query("UPDATE albums SET lastSyncedAt = :timestamp WHERE id = :albumId")
    suspend fun updateLastSyncedAt(albumId: Long, timestamp: Long)

    @Query("UPDATE albums SET framingOverrideJson = :json WHERE id = :albumId")
    suspend fun updateFramingOverride(albumId: Long, json: String?)

    @Query("UPDATE albums SET filterOverrideJson = :json WHERE id = :albumId")
    suspend fun updateFilterOverride(albumId: Long, json: String?)

    @Query("UPDATE albums SET favoriteWeight = :weight WHERE id = :albumId")
    suspend fun updateFavoriteWeight(albumId: Long, weight: Int)

    @Query("DELETE FROM albums WHERE id = :albumId")
    suspend fun deleteAlbum(albumId: Long)
}

@Dao
interface AlbumSourceDao {
    @Query("SELECT * FROM album_sources WHERE albumId = :albumId ORDER BY sourceType ASC, displayName ASC")
    fun observeSources(albumId: Long): Flow<List<AlbumSourceEntity>>

    @Query("SELECT * FROM album_sources WHERE albumId = :albumId ORDER BY id ASC")
    suspend fun getSources(albumId: Long): List<AlbumSourceEntity>

    @Query("SELECT * FROM album_sources WHERE albumId = :albumId AND uri = :uri LIMIT 1")
    suspend fun findByUri(albumId: Long, uri: String): AlbumSourceEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSource(source: AlbumSourceEntity): Long

    @Query("UPDATE album_sources SET includeSubfolders = :includeSubfolders WHERE id = :sourceId")
    suspend fun setIncludeSubfolders(sourceId: Long, includeSubfolders: Boolean)

    @Query("UPDATE album_sources SET uri = :newUri, displayName = :newDisplayName WHERE id = :sourceId")
    suspend fun updateSourceUri(sourceId: Long, newUri: String, newDisplayName: String)

    @Query("DELETE FROM album_sources WHERE id = :sourceId")
    suspend fun deleteSource(sourceId: Long)

    @Query("SELECT COUNT(*) FROM album_sources WHERE uri = :uri")
    suspend fun countReferencesToUri(uri: String): Int
}

@Dao
interface MediaItemDao {
    @Query("SELECT * FROM media_items WHERE albumId = :albumId")
    suspend fun getAllForAlbum(albumId: Long): List<MediaItemEntity>

    @Query("SELECT * FROM media_items WHERE albumId = :albumId ORDER BY displayName COLLATE NOCASE ASC")
    fun observeAllForAlbum(albumId: Long): Flow<List<MediaItemEntity>>

    @Query("UPDATE media_items SET framingOverrideJson = NULL WHERE albumId = :albumId")
    suspend fun clearFramingOverridesForAlbum(albumId: Long)

    @Query("UPDATE media_items SET filterOverrideJson = NULL WHERE albumId = :albumId")
    suspend fun clearFilterOverridesForAlbum(albumId: Long)

    @Query("SELECT id FROM media_items WHERE albumId = :albumId")
    suspend fun getAllIdsForAlbum(albumId: Long): List<Long>

    @Query("SELECT * FROM media_items WHERE id = :mediaId LIMIT 1")
    suspend fun getById(mediaId: Long): MediaItemEntity?

    @Query("SELECT * FROM media_items ORDER BY id ASC")
    suspend fun getAll(): List<MediaItemEntity>

    @Query("SELECT * FROM media_items WHERE id IN (SELECT MIN(id) FROM media_items GROUP BY albumId)")
    fun observeFirstOfEachAlbum(): Flow<List<MediaItemEntity>>

    @Query(
        """
        SELECT * FROM media_items
        WHERE framingOverrideJson IS NOT NULL OR filterOverrideJson IS NOT NULL
        ORDER BY id ASC
        """
    )
    suspend fun getAllCustomized(): List<MediaItemEntity>

    @Query("SELECT * FROM media_items WHERE substr(documentUri, -length(:suffix)) = :suffix ORDER BY id ASC")
    suspend fun getByUriSuffix(suffix: String): List<MediaItemEntity>

    @Query("SELECT * FROM media_items WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<Long>): List<MediaItemEntity>

    @Query("SELECT * FROM media_items WHERE sourceId = :sourceId")
    suspend fun getAllForSource(sourceId: Long): List<MediaItemEntity>

    @Query("SELECT COUNT(*) FROM media_items WHERE albumId = :albumId")
    suspend fun countForAlbum(albumId: Long): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(items: List<MediaItemEntity>): List<Long>

    @Update
    suspend fun updateAll(items: List<MediaItemEntity>)

    @Query("DELETE FROM media_items WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("UPDATE media_items SET framingOverrideJson = :json WHERE id = :mediaId")
    suspend fun updateFramingOverride(mediaId: Long, json: String?)

    @Query("UPDATE media_items SET filterOverrideJson = :json WHERE id = :mediaId")
    suspend fun updateFilterOverride(mediaId: Long, json: String?)

    @Query("UPDATE media_items SET isFavorite = :isFavorite WHERE id = :mediaId")
    suspend fun setFavorite(mediaId: Long, isFavorite: Boolean)

    @Query("SELECT id FROM media_items WHERE albumId = :albumId AND isFavorite = 1")
    suspend fun getFavoriteIdsForAlbum(albumId: Long): List<Long>
}

@Dao
interface ShuffleDao {
    @Query("SELECT mediaId FROM shuffle_entries WHERE albumId = :albumId ORDER BY position ASC")
    fun observeOrder(albumId: Long): Flow<List<Long>>

    @Query("SELECT * FROM shuffle_entries WHERE albumId = :albumId ORDER BY position ASC")
    suspend fun getAllForAlbum(albumId: Long): List<ShuffleEntryEntity>

    @Query("SELECT * FROM shuffle_entries WHERE albumId = :albumId AND position = :position LIMIT 1")
    suspend fun getAtPosition(albumId: Long, position: Int): ShuffleEntryEntity?

    @Query("SELECT * FROM shuffle_entries WHERE albumId = :albumId AND mediaId = :mediaId LIMIT 1")
    suspend fun findByMediaId(albumId: Long, mediaId: Long): ShuffleEntryEntity?

    @Query(
        """
        SELECT * FROM shuffle_entries
        WHERE albumId = :albumId AND position BETWEEN :fromPos AND :toPos
        ORDER BY position ASC
        """
    )
    suspend fun getRange(albumId: Long, fromPos: Int, toPos: Int): List<ShuffleEntryEntity>

    @Query("SELECT * FROM shuffle_entries WHERE albumId = :albumId AND played = 0 ORDER BY position ASC LIMIT 1")
    suspend fun getNextUnplayed(albumId: Long): ShuffleEntryEntity?

    @Query("SELECT COALESCE(MAX(position), -1) FROM shuffle_entries WHERE albumId = :albumId")
    suspend fun getMaxPosition(albumId: Long): Int

    @Query("SELECT * FROM shuffle_entries WHERE albumId = :albumId AND played = 0 ORDER BY position ASC")
    suspend fun getUnplayedEntries(albumId: Long): List<ShuffleEntryEntity>

    @Query("SELECT COUNT(*) FROM shuffle_entries WHERE albumId = :albumId")
    suspend fun countEntries(albumId: Long): Int

    @Query("SELECT COUNT(*) FROM shuffle_entries WHERE albumId = :albumId AND played = 1")
    suspend fun countPlayed(albumId: Long): Int

    @Query("UPDATE shuffle_entries SET played = 1 WHERE albumId = :albumId AND position <= :upToPosition")
    suspend fun markPlayedUpTo(albumId: Long, upToPosition: Int)

    @Query("UPDATE shuffle_entries SET played = 1 WHERE albumId = :albumId AND position = :position")
    suspend fun markPlayed(albumId: Long, position: Int)

    @Query("UPDATE shuffle_entries SET played = 1 WHERE albumId = :albumId AND mediaId = :mediaId")
    suspend fun markPlayedByMediaId(albumId: Long, mediaId: Long)

    @Query("DELETE FROM shuffle_entries WHERE albumId = :albumId")
    suspend fun clearForAlbum(albumId: Long)

    @Query("DELETE FROM shuffle_entries WHERE albumId = :albumId AND played = 0")
    suspend fun clearUnplayedForAlbum(albumId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entries: List<ShuffleEntryEntity>)

    @Transaction
    suspend fun replaceQueue(albumId: Long, entries: List<ShuffleEntryEntity>) {
        clearForAlbum(albumId)
        if (entries.isNotEmpty()) {
            entries.chunked(500).forEach { insertAll(it) }
        }
    }
}

@Dao
interface PlaybackStateDao {
    @Query("SELECT * FROM playback_state WHERE id = 1")
    suspend fun getState(): PlaybackStateEntity?

    @Query("SELECT * FROM playback_state WHERE id = 1")
    fun observeState(): Flow<PlaybackStateEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveState(state: PlaybackStateEntity)

    @Insert
    suspend fun insertHistory(entry: PlaybackHistoryEntity): Long

    @Query("SELECT * FROM playback_history WHERE albumId = :albumId ORDER BY id DESC LIMIT 1")
    suspend fun getLatestHistory(albumId: Long): PlaybackHistoryEntity?

    @Query("DELETE FROM playback_history WHERE id = :id")
    suspend fun deleteHistoryById(id: Long)

    @Query(
        """
        DELETE FROM playback_history
        WHERE albumId = :albumId AND id NOT IN (
            SELECT id FROM playback_history WHERE albumId = :albumId ORDER BY id DESC LIMIT :maxEntries
        )
        """
    )
    suspend fun trimHistory(albumId: Long, maxEntries: Int = 100)
}

@Dao
interface PendingMediaOverrideDao {
    @Query("SELECT COUNT(*) FROM pending_media_overrides WHERE albumId = :albumId")
    fun observeCountForAlbum(albumId: Long): Flow<Int>

    @Query("SELECT * FROM pending_media_overrides WHERE albumId = :albumId")
    suspend fun getAllForAlbum(albumId: Long): List<PendingMediaOverrideEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entries: List<PendingMediaOverrideEntity>)

    @Query("DELETE FROM pending_media_overrides WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("DELETE FROM pending_media_overrides WHERE albumId = :albumId")
    suspend fun clearForAlbum(albumId: Long)
}
