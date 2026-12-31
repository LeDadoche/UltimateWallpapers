// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import io.github.ultimatewallpapers.data.model.MediaType
import io.github.ultimatewallpapers.data.model.SourceType

class DbConverters {
    @TypeConverter
    fun fromMediaType(value: MediaType): String = value.name

    @TypeConverter
    fun toMediaType(value: String): MediaType = MediaType.valueOf(value)

    @TypeConverter
    fun fromSourceType(value: SourceType): String = value.name

    @TypeConverter
    fun toSourceType(value: String): SourceType = SourceType.valueOf(value)
}

@Database(
    entities = [
        AlbumEntity::class,
        AlbumSourceEntity::class,
        MediaItemEntity::class,
        ShuffleEntryEntity::class,
        PlaybackHistoryEntity::class,
        PlaybackStateEntity::class,
        PendingMediaOverrideEntity::class,
    ],
    version = 5,
    exportSchema = true,
)
@TypeConverters(DbConverters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun albumDao(): AlbumDao
    abstract fun albumSourceDao(): AlbumSourceDao
    abstract fun mediaItemDao(): MediaItemDao
    abstract fun shuffleDao(): ShuffleDao
    abstract fun playbackStateDao(): PlaybackStateDao
    abstract fun pendingMediaOverrideDao(): PendingMediaOverrideDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE playback_state ADD COLUMN currentQueuePosition INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `pending_media_overrides` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `albumId` INTEGER NOT NULL,
                        `documentUri` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `mediaType` TEXT NOT NULL,
                        `sizeBytes` INTEGER NOT NULL,
                        `relativePathHint` TEXT,
                        `framingOverrideJson` TEXT,
                        `filterOverrideJson` TEXT,
                        FOREIGN KEY(`albumId`) REFERENCES `albums`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_pending_media_overrides_albumId` ON `pending_media_overrides` (`albumId`)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_pending_media_overrides_albumId_documentUri` ON `pending_media_overrides` (`albumId`, `documentUri`)"
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE media_items ADD COLUMN isFavorite INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE pending_media_overrides ADD COLUMN isFavorite INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        /** Albums start without a weight of their own, so they keep following the previous app-wide choice. */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE albums ADD COLUMN favoriteWeight INTEGER")
            }
        }

        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "ultimate_wallpapers.db",
            )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .build()
    }
}
