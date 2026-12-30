// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers

import android.app.Application
import io.github.ultimatewallpapers.data.db.AppDatabase
import io.github.ultimatewallpapers.data.prefs.SettingsRepository
import io.github.ultimatewallpapers.data.repository.AlbumAutoSync
import io.github.ultimatewallpapers.data.repository.WallpaperRepository
import io.github.ultimatewallpapers.wallpaper.WallpaperCommandBus

class UltimateWallpapersApp : Application() {
    lateinit var database: AppDatabase
        private set
    lateinit var settingsRepository: SettingsRepository
        private set
    lateinit var commandBus: WallpaperCommandBus
        private set
    lateinit var repository: WallpaperRepository
        private set
    lateinit var albumAutoSync: AlbumAutoSync
        private set

    override fun onCreate() {
        super.onCreate()
        database = AppDatabase.create(this)
        settingsRepository = SettingsRepository(this)
        commandBus = WallpaperCommandBus()
        repository = WallpaperRepository(
            context = this,
            db = database,
            settingsRepository = settingsRepository,
            commandBus = commandBus,
        )
        albumAutoSync = AlbumAutoSync(this, repository).also { it.start() }
    }
}
