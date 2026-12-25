// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers.tiles

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import io.github.ultimatewallpapers.R
import io.github.ultimatewallpapers.UltimateWallpapersApp
import io.github.ultimatewallpapers.wallpaper.WallpaperCommand

class NextWallpaperTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            state = Tile.STATE_INACTIVE
            subtitle = getString(R.string.tile_next_subtitle)
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        val app = applicationContext as UltimateWallpapersApp
        app.commandBus.send(WallpaperCommand.Next)
    }
}
