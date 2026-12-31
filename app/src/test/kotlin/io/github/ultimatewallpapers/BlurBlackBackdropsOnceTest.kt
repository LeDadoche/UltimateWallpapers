// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers

import android.app.Application
import android.net.Uri
import android.provider.MediaStore
import io.github.ultimatewallpapers.data.db.AlbumEntity
import io.github.ultimatewallpapers.data.db.AlbumSourceEntity
import io.github.ultimatewallpapers.data.db.AppDatabase
import io.github.ultimatewallpapers.data.db.MediaItemEntity
import io.github.ultimatewallpapers.data.model.BackdropMode
import io.github.ultimatewallpapers.data.model.FilterConfig
import io.github.ultimatewallpapers.data.model.FitMode
import io.github.ultimatewallpapers.data.model.FramingConfig
import io.github.ultimatewallpapers.data.model.MediaType
import io.github.ultimatewallpapers.data.model.SourceType
import io.github.ultimatewallpapers.data.prefs.SettingsRepository
import io.github.ultimatewallpapers.data.repository.WallpaperRepository
import io.github.ultimatewallpapers.wallpaper.WallpaperCommandBus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class BlurBlackBackdropsOnceTest {

    private val context get() = RuntimeEnvironment.getApplication()
    private val db by lazy { AppDatabase.create(context) }
    private val settings by lazy { SettingsRepository(context) }
    private val repository by lazy { WallpaperRepository(context, db, settings, WallpaperCommandBus()) }

    @After
    fun close() = db.close()

    private suspend fun addMedia(vararg names: String): List<Long> {
        val albumId = db.albumDao().insertAlbum(AlbumEntity(name = "Album"))
        val sourceId = db.albumSourceDao().insertSource(
            AlbumSourceEntity(albumId = albumId, uri = "content://f", sourceType = SourceType.FOLDER, displayName = "f"),
        )
        return db.mediaItemDao().insertAll(
            names.map {
                MediaItemEntity(
                    albumId = albumId,
                    sourceId = sourceId,
                    documentUri = "content://f/$it",
                    displayName = it,
                    mediaType = MediaType.PHOTO,
                    mimeType = "image/jpeg",
                )
            },
        )
    }

    private suspend fun configOf(id: Long) =
        repository.resolveVisualConfig(repository.getMediaById(id)!!, settings.settingsFlow.first())

    @Test
    fun `stored black backdrops become blurred once, after a backup`() = runBlocking {
        val black = FramingConfig(fitMode = FitMode.FIT, zoom = 0.9f, backdropMode = BackdropMode.SOLID_COLOR)
        val white = black.copy(backdropColorArgb = 0xFFFFFFFFL)
        val filters = FilterConfig(brightness = 0.1f)
        val (blackId, whiteId, untouchedId) = addMedia("black", "white", "untouched")
        repository.saveMediaVisualOverride(blackId, black, filters)
        repository.saveMediaVisualOverride(whiteId, white, filters)
        settings.updateGlobalFraming(black)
        val backup = ByteArrayOutputStream()
        shadowOf(context.contentResolver).registerOutputStream(expectedBackupUri(), backup)

        assertEquals(1, repository.blurBlackBackdropsOnce())

        assertEquals(black.copy(backdropMode = BackdropMode.AMBIENT_BLUR), configOf(blackId).framing)
        assertEquals(filters, configOf(blackId).filters)
        assertEquals(white, configOf(whiteId).framing)
        assertEquals(BackdropMode.AMBIENT_BLUR, configOf(untouchedId).framing.backdropMode)
        assertTrue("SOLID_COLOR" in backup.toString())

        // Black chosen from now on is a real choice
        repository.saveMediaVisualOverride(blackId, black, filters)
        assertEquals(0, repository.blurBlackBackdropsOnce())
        assertEquals(black, configOf(blackId).framing)
    }

    /** Robolectric numbers inserted rows itself: the first one is what the repository will write to. */
    private fun expectedBackupUri(): Uri =
        Uri.withAppendedPath(MediaStore.Downloads.EXTERNAL_CONTENT_URI, "1")
}
