// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import io.github.ultimatewallpapers.data.backup.BackupAlbum
import io.github.ultimatewallpapers.data.backup.BackupDocument
import io.github.ultimatewallpapers.data.backup.BackupImportMode
import io.github.ultimatewallpapers.data.backup.BackupSettings
import io.github.ultimatewallpapers.data.db.AlbumEntity
import io.github.ultimatewallpapers.data.db.AlbumSourceEntity
import io.github.ultimatewallpapers.data.db.AppDatabase
import io.github.ultimatewallpapers.data.db.MediaItemEntity
import io.github.ultimatewallpapers.data.db.ShuffleEntryEntity
import io.github.ultimatewallpapers.data.model.AppSettings
import io.github.ultimatewallpapers.data.model.MediaType
import io.github.ultimatewallpapers.data.model.SourceType
import io.github.ultimatewallpapers.data.prefs.SettingsRepository
import io.github.ultimatewallpapers.data.repository.WallpaperRepository
import io.github.ultimatewallpapers.wallpaper.WallpaperCommandBus
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AlbumFavoriteWeightTest {

    private val context get() = RuntimeEnvironment.getApplication()
    private val db by lazy { AppDatabase.create(context) }
    private val settings by lazy { SettingsRepository(context) }
    private val repository by lazy { WallpaperRepository(context, db, settings, WallpaperCommandBus()) }

    @After
    fun close() = db.close()

    /** An album of ten media, the first of which is a favorite, with a queue built for the given weight. */
    private suspend fun addAlbum(name: String, queueWeight: Int): Long {
        val albumId = db.albumDao().insertAlbum(AlbumEntity(name = name))
        val sourceId = db.albumSourceDao().insertSource(
            AlbumSourceEntity(albumId = albumId, uri = "content://$name", sourceType = SourceType.FOLDER, displayName = name),
        )
        val ids = db.mediaItemDao().insertAll(
            (0 until 10).map {
                MediaItemEntity(
                    albumId = albumId,
                    sourceId = sourceId,
                    documentUri = "content://$name/$it",
                    displayName = "$it.jpg",
                    mediaType = MediaType.PHOTO,
                    mimeType = "image/jpeg",
                    isFavorite = it == 0,
                )
            },
        )
        val order = ids + List(queueWeight - 1) { ids.first() }
        db.shuffleDao().insertAll(order.mapIndexed { index, id -> ShuffleEntryEntity(albumId, index, id) })
        return albumId
    }

    private suspend fun favoriteCountInQueue(albumId: Long): Int {
        val favorite = db.mediaItemDao().getFavoriteIdsForAlbum(albumId).single()
        return db.shuffleDao().getAllForAlbum(albumId).count { it.mediaId == favorite }
    }

    @Test
    fun choosingAWeightOnlyChangesThatAlbum() = runBlocking {
        settings.replaceAllSettings(AppSettings(favoriteWeight = 4))
        val small = addAlbum("Small", queueWeight = 4)
        val large = addAlbum("Large", queueWeight = 4)

        repository.updateFavoriteWeight(small, 2)

        assertEquals(2, favoriteCountInQueue(small))
        assertEquals(4, favoriteCountInQueue(large))
        // Later changes to the favorites use the weight of each album
        for ((albumId, expected) in listOf(small to 2, large to 4)) {
            val favorite = db.mediaItemDao().getFavoriteIdsForAlbum(albumId).single()
            repository.toggleMediaFavorite(favorite)
            repository.toggleMediaFavorite(favorite)
            assertEquals(expected, favoriteCountInQueue(albumId))
        }
        val exported = repository.buildFullBackupDocument().albums.associate { it.name to it.favoriteWeight }
        assertEquals(mapOf("Small" to 2, "Large" to 4), exported)
    }

    @Test
    fun backupFromBeforeGivesItsWeightToEveryAlbum() = runBlocking {
        val old = BackupDocument(
            settings = BackupSettings(favoriteWeight = 5),
            albums = listOf(BackupAlbum(name = "A"), BackupAlbum(name = "B")),
        )
        // Even when the settings themselves are left out of the import
        repository.importBackup(old, importSettings = false, importAlbums = true, BackupImportMode.MERGE)
        val weights = db.albumDao().getAllAlbums().filter { it.name in listOf("A", "B") }.map { it.favoriteWeight }
        assertEquals(listOf(5, 5), weights)

        // An album exported alone has no weight: importing it again keeps the current choice
        repository.importBackup(old.copy(settings = null), false, true, BackupImportMode.MERGE)
        assertEquals(5, db.albumDao().findByNameIgnoreCase("A")?.favoriteWeight)
    }

    @Test
    fun updateFromVersion4KeepsAlbumsAndTheirWeight() = runBlocking {
        createVersion4Database()
        settings.replaceAllSettings(AppSettings(favoriteWeight = 4))

        // Opening also makes Room compare the migrated tables with the expected ones
        val album = db.albumDao().getAllAlbums().single()
        assertEquals("Holidays", album.name)
        assertEquals(1234L, album.lastSyncedAt)
        assertNotNull(db.mediaItemDao().getAll().single { it.isFavorite })
        assertEquals(null, album.favoriteWeight)
        assertEquals(4, repository.buildFullBackupDocument().albums.single().favoriteWeight)
    }

    private fun createVersion4Database() {
        val path = context.getDatabasePath("ultimate_wallpapers.db").apply { parentFile?.mkdirs() }
        val schema = Json.parseToJsonElement(
            File("schemas/io.github.ultimatewallpapers.data.db.AppDatabase/4.json").readText(),
        ).jsonObject.getValue("database").jsonObject
        SQLiteDatabase.openOrCreateDatabase(path, null).use { old ->
            for (entity in schema.getValue("entities").jsonArray.map { it.jsonObject }) {
                val table = entity.getValue("tableName").jsonPrimitive.content
                val statements = listOf(entity) + entity["indices"]?.jsonArray.orEmpty().map { it.jsonObject }
                for (statement in statements) {
                    old.execSQL(statement.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table))
                }
            }
            schema.getValue("setupQueries").jsonArray.forEach { old.execSQL(it.jsonPrimitive.content) }
            old.execSQL("INSERT INTO albums (id, name, isActive, lastSyncedAt) VALUES (1, 'Holidays', 1, 1234)")
            old.execSQL(
                "INSERT INTO album_sources (id, albumId, uri, sourceType, includeSubfolders, displayName) " +
                    "VALUES (1, 1, 'content://f', 'FOLDER', 1, 'f')",
            )
            old.execSQL(
                "INSERT INTO media_items (id, albumId, sourceId, documentUri, displayName, mediaType, mimeType, " +
                    "sizeBytes, lastModified, isFavorite) " +
                    "VALUES (1, 1, 1, 'content://f/1', '1.jpg', 'PHOTO', 'image/jpeg', 0, 0, 1)",
            )
            old.version = 4
        }
    }
}
