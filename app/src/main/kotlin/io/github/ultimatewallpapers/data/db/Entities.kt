// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import io.github.ultimatewallpapers.data.model.MediaType
import io.github.ultimatewallpapers.data.model.SourceType

@Entity(tableName = "albums")
data class AlbumEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val isActive: Boolean = false,
    val framingOverrideJson: String? = null,
    val filterOverrideJson: String? = null,
    val lastSyncedAt: Long = 0L,
    /** Null until chosen for this album: the app-wide default applies. */
    val favoriteWeight: Int? = null,
)

@Entity(
    tableName = "album_sources",
    foreignKeys = [
        ForeignKey(
            entity = AlbumEntity::class,
            parentColumns = ["id"],
            childColumns = ["albumId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["albumId"]),
        Index(value = ["albumId", "uri"], unique = true),
    ],
)
data class AlbumSourceEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val albumId: Long,
    val uri: String,
    val sourceType: SourceType,
    val includeSubfolders: Boolean = true,
    val displayName: String,
)

@Entity(
    tableName = "media_items",
    foreignKeys = [
        ForeignKey(
            entity = AlbumEntity::class,
            parentColumns = ["id"],
            childColumns = ["albumId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = AlbumSourceEntity::class,
            parentColumns = ["id"],
            childColumns = ["sourceId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["albumId"]),
        Index(value = ["sourceId"]),
        Index(value = ["albumId", "documentUri"], unique = true),
    ],
)
data class MediaItemEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val albumId: Long,
    val sourceId: Long,
    val documentUri: String,
    val displayName: String,
    val mediaType: MediaType,
    val mimeType: String,
    val sizeBytes: Long = 0L,
    val lastModified: Long = 0L,
    val framingOverrideJson: String? = null,
    val filterOverrideJson: String? = null,
    val isFavorite: Boolean = false,
)

@Entity(
    tableName = "shuffle_entries",
    primaryKeys = ["albumId", "position"],
    foreignKeys = [
        ForeignKey(
            entity = AlbumEntity::class,
            parentColumns = ["id"],
            childColumns = ["albumId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = MediaItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["mediaId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["albumId", "played", "position"]),
        Index(value = ["mediaId"]),
    ],
)
data class ShuffleEntryEntity(
    val albumId: Long,
    val position: Int,
    val mediaId: Long,
    val played: Boolean = false,
)

@Entity(
    tableName = "playback_history",
    foreignKeys = [
        ForeignKey(
            entity = AlbumEntity::class,
            parentColumns = ["id"],
            childColumns = ["albumId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = MediaItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["mediaId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["albumId", "id"]),
        Index(value = ["mediaId"]),
    ],
)
data class PlaybackHistoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val albumId: Long,
    val mediaId: Long,
    val shownAt: Long,
)

@Entity(tableName = "playback_state")
data class PlaybackStateEntity(
    @PrimaryKey
    val id: Int = 1,
    val activeAlbumId: Long? = null,
    val currentMediaId: Long? = null,
    val currentVideoPositionMs: Long = 0L,
    val accumulatedUnlockedMs: Long = 0L,
    val currentQueuePosition: Int = 0,
)

/**
 * Stores per-media visual customizations imported from a JSON backup until their SAF
 * folder/file is scanned (or re-authorized after reinstall / device migration).
 * Automatically matched & consumed during album sync.
 */
@Entity(
    tableName = "pending_media_overrides",
    foreignKeys = [
        ForeignKey(
            entity = AlbumEntity::class,
            parentColumns = ["id"],
            childColumns = ["albumId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["albumId"]),
        Index(value = ["albumId", "documentUri"], unique = true),
    ],
)
data class PendingMediaOverrideEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val albumId: Long,
    val documentUri: String,
    val displayName: String,
    val mediaType: MediaType,
    val sizeBytes: Long = 0L,
    val relativePathHint: String? = null,
    val framingOverrideJson: String? = null,
    val filterOverrideJson: String? = null,
    val isFavorite: Boolean = false,
)

data class AlbumSummary(
    val id: Long,
    val name: String,
    val isActive: Boolean,
    val lastSyncedAt: Long,
    val photoCount: Int,
    val videoCount: Int,
    val sourceCount: Int,
    val favoriteWeight: Int? = null,
) {
    val totalMediaCount: Int get() = photoCount + videoCount
}
