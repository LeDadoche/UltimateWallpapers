// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers.ui

import io.github.ultimatewallpapers.data.db.MediaItemEntity
import kotlin.math.abs

/** What the editor does when the phone moves on to another wallpaper. */
enum class WallpaperChangeReaction { NONE, FOLLOW, NOTIFY }

/** Moving from one photo to the next in the editor. */
object EditorNavigation {
    /** Effects alone do not make a photo "already set". Copying the settings of another photo does. */
    fun isFramed(media: MediaItemEntity): Boolean = media.framingOverrideJson != null

    /**
     * An untouched photo makes way for the new wallpaper. One that was edited stays, and so does one
     * from another album, which was opened on purpose.
     */
    fun reactionToWallpaperChange(
        editing: MediaItemEntity?,
        isEdited: Boolean,
        wallpaper: MediaItemEntity?,
    ): WallpaperChangeReaction = when {
        editing == null || wallpaper == null || editing.id == wallpaper.id -> WallpaperChangeReaction.NONE
        isEdited || editing.albumId != wallpaper.albumId -> WallpaperChangeReaction.NOTIFY
        else -> WallpaperChangeReaction.FOLLOW
    }

    /**
     * Place of [mediaId] in the queue, where a favorite comes several times: the one closest to [anchor].
     * @return -1 if it is not there.
     */
    fun occurrenceNear(queue: List<MediaItemEntity>, mediaId: Long?, anchor: Int): Int =
        queue.indices.filter { queue[it].id == mediaId }.minByOrNull { abs(it - anchor) } ?: -1

    /** Next (or previous) media of the queue other than the one at [current], see [neighborIndex]. */
    fun neighborInQueue(
        queue: List<MediaItemEntity>,
        current: Int,
        forward: Boolean,
        onlyUnframed: Boolean,
    ): Int? {
        val currentId = queue.getOrNull(current)?.id
        return neighborIndex(queue.size, current, forward) {
            queue[it].id != currentId && (!onlyUnframed || !isFramed(queue[it]))
        }
    }

    /**
     * Closest candidate after (or before) [current], going round past the end of the list.
     * @return null when there is no candidate besides [current]. [current] may be -1 if not in the list.
     */
    fun neighborIndex(size: Int, current: Int, forward: Boolean, isCandidate: (Int) -> Boolean): Int? {
        if (size == 0) return null
        val step = if (forward) 1 else -1
        val origin = if (current < 0 && !forward) 0 else current
        return (1..size)
            .map { (origin + step * it).mod(size) }
            .firstOrNull { it != current && isCandidate(it) }
    }
}
