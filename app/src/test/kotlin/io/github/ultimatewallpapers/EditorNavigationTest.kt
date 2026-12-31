// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers

import io.github.ultimatewallpapers.data.db.MediaItemEntity
import io.github.ultimatewallpapers.data.model.MediaType
import io.github.ultimatewallpapers.ui.EditorNavigation.neighborInQueue
import io.github.ultimatewallpapers.ui.EditorNavigation.neighborIndex
import io.github.ultimatewallpapers.ui.EditorNavigation.occurrenceNear
import io.github.ultimatewallpapers.ui.EditorNavigation.reactionToWallpaperChange
import io.github.ultimatewallpapers.ui.WallpaperChangeReaction.FOLLOW
import io.github.ultimatewallpapers.ui.WallpaperChangeReaction.NONE
import io.github.ultimatewallpapers.ui.WallpaperChangeReaction.NOTIFY
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EditorNavigationTest {

    @Test
    fun goesRoundBothEndsOfTheAlbum() {
        assertEquals(0, neighborIndex(size = 3, current = 2, forward = true) { true })
        assertEquals(2, neighborIndex(size = 3, current = 0, forward = false) { true })
    }

    @Test
    fun skipsPhotosAlreadySet() {
        val unframed = setOf(0, 4)
        assertEquals(4, neighborIndex(size = 6, current = 1, forward = true) { it in unframed })
        assertEquals(0, neighborIndex(size = 6, current = 1, forward = false) { it in unframed })
    }

    @Test
    fun staysPutWhenNoOtherPhotoFits() {
        assertNull(neighborIndex(size = 0, current = -1, forward = true) { true })
        assertNull(neighborIndex(size = 1, current = 0, forward = true) { true })
        assertNull(neighborIndex(size = 4, current = 2, forward = true) { it == 2 })
    }

    @Test
    fun startsFromAnEndWhenThePhotoIsNotInTheAlbum() {
        assertEquals(0, neighborIndex(size = 3, current = -1, forward = true) { true })
        assertEquals(2, neighborIndex(size = 3, current = -1, forward = false) { true })
    }

    private fun queueOf(vararg ids: Long, framed: Set<Long> = emptySet()) = ids.map { id ->
        MediaItemEntity(
            id = id,
            albumId = 1L,
            sourceId = 1L,
            documentUri = "content://media/$id",
            displayName = "$id.jpg",
            mediaType = MediaType.PHOTO,
            mimeType = "image/jpeg",
            sizeBytes = 1L,
            lastModified = 1L,
            framingOverrideJson = if (id in framed) "{}" else null,
        )
    }

    @Test
    fun followsTheQueueFromTheRightPlaceOfAFavorite() {
        val queue = queueOf(7, 3, 5, 9, 7, 2)
        assertEquals(4, occurrenceNear(queue, mediaId = 7, anchor = 4))
        assertEquals(0, occurrenceNear(queue, mediaId = 7, anchor = 1))
        assertEquals(-1, occurrenceNear(queue, mediaId = 8, anchor = 1))
        assertEquals(5, neighborInQueue(queue, current = 4, forward = true, onlyUnframed = false))
        assertEquals(3, neighborInQueue(queue, current = 4, forward = false, onlyUnframed = false))
    }

    @Test
    fun neverOffersAnotherPlaceOfThePhotoBeingEdited() {
        assertNull(neighborInQueue(queueOf(7, 7), current = 0, forward = true, onlyUnframed = false))
        val queue = queueOf(7, 3, 7, framed = setOf(3))
        assertNull(neighborInQueue(queue, current = 0, forward = true, onlyUnframed = true))
    }

    @Test
    fun onlyAnUntouchedPhotoMakesWayForTheNewWallpaper() {
        val (editing, wallpaper) = queueOf(7, 3)
        assertEquals(FOLLOW, reactionToWallpaperChange(editing, isEdited = false, wallpaper))
        assertEquals(NOTIFY, reactionToWallpaperChange(editing, isEdited = true, wallpaper))
        assertEquals(NOTIFY, reactionToWallpaperChange(editing.copy(albumId = 2L), isEdited = false, wallpaper))
        assertEquals(NONE, reactionToWallpaperChange(editing, isEdited = true, editing))
        assertEquals(NONE, reactionToWallpaperChange(null, isEdited = false, wallpaper))
    }
}
