// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers

import android.os.Looper
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import io.github.ultimatewallpapers.data.db.AlbumSourceEntity
import io.github.ultimatewallpapers.data.db.MediaItemEntity
import io.github.ultimatewallpapers.data.model.FilterConfig
import io.github.ultimatewallpapers.data.model.FramingConfig
import io.github.ultimatewallpapers.data.model.MediaType
import io.github.ultimatewallpapers.data.model.SourceType
import io.github.ultimatewallpapers.data.prefs.LastPlace
import io.github.ultimatewallpapers.ui.AppScreen
import io.github.ultimatewallpapers.ui.MainViewModel
import java.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The editor and the start of the app, with the real database and settings. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WallpaperFollowingTest {
    private val app = ApplicationProvider.getApplicationContext<UltimateWallpapersApp>()
    private val editor = listOf(AppScreen.HOME.name, AppScreen.EDITOR.name)
    private var store = ViewModelStore()

    private val photos: List<Long> = runBlocking {
        app.settingsRepository.saveLastPlace(LastPlace())
        val album = app.repository.ensureDefaultAlbum()
        val source = app.database.albumSourceDao().insertSource(
            AlbumSourceEntity(albumId = album.id, uri = "content://none/tree/a", sourceType = SourceType.FOLDER, displayName = "a"),
        )
        app.database.mediaItemDao().insertAll(
            (1..3).map {
                MediaItemEntity(
                    albumId = album.id,
                    sourceId = source,
                    documentUri = "content://none/$it",
                    displayName = "$it.jpg",
                    mediaType = MediaType.PHOTO,
                    mimeType = "image/jpeg",
                )
            },
        )
    }

    @After
    fun tearDown() {
        collectors.forEach { it.cancel() }
        store.clear()
    }

    private fun waitUntil(what: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 10_000
        while (!condition()) {
            check(System.currentTimeMillis() < deadline) { "Timed out: $what" }
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
    }

    private fun settle() = repeat(60) {
        shadowOf(Looper.getMainLooper()).idle()
        Thread.sleep(5)
    }

    private fun startApp(wallpaper: Long): MainViewModel {
        app.commandBus.updateStatus { it.copy(currentMediaId = wallpaper) }
        store = ViewModelStore()
        val factory = ViewModelProvider.AndroidViewModelFactory(app)
        val viewModel = ViewModelProvider(store, factory)[MainViewModel::class.java]
        waitUntil("the start") { viewModel.startScreens.value != null && viewModel.editingMedia.value != null }
        settle()
        viewModel.onWallpaperSeen(wallpaper, isEditorOpen = false, isComingBack = true)
        return viewModel
    }

    private fun MainViewModel.changeWallpaper(id: Long, isComingBack: Boolean = true) {
        app.commandBus.updateStatus { it.copy(currentMediaId = id) }
        onWallpaperSeen(id, isEditorOpen = true, isComingBack = isComingBack)
        settle()
    }

    private val edits = FilterConfig(brightness = 0.3f)

    private fun MainViewModel.edit(secondsAgo: Long) {
        updateDraftFilters(edits)
        settle()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(secondsAgo))
        settle()
    }

    private fun MainViewModel.assertShows(id: Long, canReturn: Boolean) {
        assertEquals(id, editingMedia.value?.id)
        assertEquals(canReturn, canReturnToLeftMedia.value)
    }

    @Test
    fun anUntouchedPhotoFollowsTheWallpaperEvenWhenPickedByHand() {
        val viewModel = startApp(photos[0])
        viewModel.changeWallpaper(photos[1], isComingBack = false)
        viewModel.assertShows(photos[1], canReturn = false)

        viewModel.selectMediaForEditing(viewModel.editingMedia.value!!.copy(id = photos[0]))
        settle()
        viewModel.assertShows(photos[0], canReturn = false)
        viewModel.changeWallpaper(photos[2])
        viewModel.assertShows(photos[2], canReturn = false)
    }

    @Test
    fun comingBackLeavesAFinishedPhotoAndOneTapRestoresItWithItsHistory() {
        val viewModel = startApp(photos[0])
        viewModel.edit(secondsAgo = 6)
        viewModel.changeWallpaper(photos[1])
        viewModel.assertShows(photos[1], canReturn = true)
        // Still the way back to the edited photo after an untouched one
        viewModel.changeWallpaper(photos[2])
        viewModel.assertShows(photos[2], canReturn = true)

        viewModel.returnToLeftMedia()
        settle()
        viewModel.assertShows(photos[0], canReturn = false)
        assertEquals(edits, viewModel.draftVisualConfig.value.filters)
        viewModel.undoLastDraftEdit()
        assertEquals(FilterConfig(), viewModel.draftVisualConfig.value.filters)
        settle()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        settle()
        assertNull(runBlocking { app.repository.getMediaById(photos[0]) }?.filterOverrideJson)
    }

    @Test
    fun neverLeavesAPhotoBeingEdited() {
        val viewModel = startApp(photos[0])
        viewModel.edit(secondsAgo = 1)
        viewModel.changeWallpaper(photos[1])
        viewModel.assertShows(photos[0], canReturn = false)

        // The wallpaper changed from a tile, with the app still in front
        viewModel.edit(secondsAgo = 60)
        viewModel.changeWallpaper(photos[2], isComingBack = false)
        viewModel.assertShows(photos[0], canReturn = false)

        viewModel.jumpToCurrentWallpaper()
        settle()
        viewModel.assertShows(photos[2], canReturn = true)
    }

    @Test
    fun aPhotoEditedWhileTheWallpaperLoadsStays() {
        val viewModel = startApp(photos[0])
        app.commandBus.updateStatus { it.copy(currentMediaId = photos[1]) }
        viewModel.onWallpaperSeen(photos[1], isEditorOpen = true, isComingBack = true)
        viewModel.updateDraftFilters(edits)
        settle()
        assertEquals(photos[0], viewModel.editingMedia.value?.id)
        assertEquals(edits, viewModel.draftVisualConfig.value.filters)
    }

    private fun startOnAFramedPhoto(): MainViewModel {
        runBlocking { app.repository.saveMediaVisualOverride(photos[0], FramingConfig(zoom = 1.5f), FilterConfig()) }
        return startApp(photos[0]).also { viewModel ->
            val collector = CoroutineScope(Dispatchers.Main).launch { viewModel.editorQueue.collect {} }
            waitUntil("the queue") { viewModel.editorQueue.value.size == 3 }
            collectors += collector
        }
    }

    private val collectors = mutableListOf<Job>()

    @Test
    fun turningTheFilterOffLeadsBackToThePhoto() {
        val viewModel = startOnAFramedPhoto()
        viewModel.edit(secondsAgo = 1)
        viewModel.setEditorOnlyUnframed(true)
        settle()
        assertNotEquals(photos[0], viewModel.editingMedia.value?.id)
        assertEquals(true, viewModel.canReturnToLeftMedia.value)
        viewModel.goToNeighborMedia(forward = true)
        settle()

        viewModel.setEditorOnlyUnframed(false)
        settle()
        viewModel.assertShows(photos[0], canReturn = false)
        assertEquals(edits, viewModel.draftVisualConfig.value.filters)
        assertEquals(1, viewModel.undoCount.value)
    }

    @Test
    fun returningFromTheFilterTurnsItOff() {
        val viewModel = startOnAFramedPhoto()
        viewModel.setEditorOnlyUnframed(true)
        settle()
        viewModel.returnToLeftMedia()
        settle()
        viewModel.assertShows(photos[0], canReturn = false)
        assertEquals(false, viewModel.editorOnlyUnframed.value)
    }

    @Test
    fun turningTheFilterOffAfterAnEditStaysOnTheEditedPhoto() {
        val viewModel = startOnAFramedPhoto()
        viewModel.setEditorOnlyUnframed(true)
        settle()
        val edited = viewModel.editingMedia.value!!.id
        viewModel.edit(secondsAgo = 1)
        viewModel.setEditorOnlyUnframed(false)
        settle()
        assertEquals(edited, viewModel.editingMedia.value?.id)
    }

    @Test
    fun reopensTheEditorOnTheWallpaperWithTheWayBackToTheEditedPhoto() {
        val before = startApp(photos[0])
        before.onScreensChanged(editor)
        before.edit(secondsAgo = 1)
        store.clear()

        val after = startApp(photos[1])
        assertEquals(listOf(AppScreen.HOME, AppScreen.EDITOR), after.startScreens.value)
        after.assertShows(photos[1], canReturn = true)
        after.returnToLeftMedia()
        settle()
        after.assertShows(photos[0], canReturn = false)
        assertEquals(edits, after.draftVisualConfig.value.filters)
    }

    @Test
    fun reopensTheEditorOnTheCurrentWallpaperWhenNothingWasEdited() {
        startApp(photos[0]).onScreensChanged(editor)
        settle()
        store.clear()

        val after = startApp(photos[1])
        assertEquals(listOf(AppScreen.HOME, AppScreen.EDITOR), after.startScreens.value)
        assertEquals(photos[1], after.editingMedia.value?.id)
    }
}
