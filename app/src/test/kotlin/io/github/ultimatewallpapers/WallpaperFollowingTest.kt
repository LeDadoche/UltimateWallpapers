// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers

import android.os.Looper
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import io.github.ultimatewallpapers.data.db.AlbumSourceEntity
import io.github.ultimatewallpapers.data.db.MediaItemEntity
import io.github.ultimatewallpapers.data.model.FilterConfig
import io.github.ultimatewallpapers.data.model.MediaType
import io.github.ultimatewallpapers.data.model.SourceType
import io.github.ultimatewallpapers.data.prefs.LastPlace
import io.github.ultimatewallpapers.ui.AppScreen
import io.github.ultimatewallpapers.ui.MainViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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
    fun tearDown() = store.clear()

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
        viewModel.onWallpaperSeen(wallpaper, isEditorOpen = false)
        return viewModel
    }

    private fun MainViewModel.changeWallpaper(id: Long) {
        app.commandBus.updateStatus { it.copy(currentMediaId = id) }
        onWallpaperSeen(id, isEditorOpen = true)
        settle()
    }

    @Test
    fun anUntouchedPhotoFollowsTheWallpaperEvenWhenPickedByHand() {
        val viewModel = startApp(photos[0])
        viewModel.changeWallpaper(photos[1])
        assertEquals(photos[1], viewModel.editingMedia.value?.id)

        viewModel.selectMediaForEditing(viewModel.editingMedia.value!!.copy(id = photos[0]))
        settle()
        assertEquals(photos[0], viewModel.editingMedia.value?.id)
        viewModel.changeWallpaper(photos[2])
        assertEquals(photos[2], viewModel.editingMedia.value?.id)
        assertNull(viewModel.editProtectedNoticeToken.value)
    }

    @Test
    fun anEditedPhotoStaysUntilEverythingIsUndone() {
        val viewModel = startApp(photos[0])
        viewModel.updateDraftFilters(FilterConfig(brightness = 0.3f))
        viewModel.flushDraft()
        settle()
        viewModel.changeWallpaper(photos[1])
        assertEquals(photos[0], viewModel.editingMedia.value?.id)
        assertNotNull(viewModel.editProtectedNoticeToken.value)

        viewModel.undoLastDraftEdit()
        viewModel.changeWallpaper(photos[2])
        assertEquals(photos[2], viewModel.editingMedia.value?.id)
    }

    @Test
    fun aPhotoEditedWhileTheWallpaperLoadsStays() {
        val viewModel = startApp(photos[0])
        viewModel.selectCurrentLiveMediaForEditing(onlyIfUntouched = true)
        app.commandBus.updateStatus { it.copy(currentMediaId = photos[1]) }
        viewModel.updateDraftFilters(FilterConfig(brightness = 0.3f))
        settle()
        assertEquals(photos[0], viewModel.editingMedia.value?.id)
        assertEquals(0.3f, viewModel.draftVisualConfig.value.filters.brightness)
    }

    @Test
    fun reopensTheEditorOnTheEditedPhoto() {
        val before = startApp(photos[0])
        before.onScreensChanged(editor)
        before.updateDraftFilters(FilterConfig(brightness = 0.3f))
        before.flushDraft()
        settle()
        store.clear()

        val after = startApp(photos[1])
        assertEquals(listOf(AppScreen.HOME, AppScreen.EDITOR), after.startScreens.value)
        assertEquals(photos[0], after.editingMedia.value?.id)
        assertEquals(0.3f, after.draftVisualConfig.value.filters.brightness)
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
